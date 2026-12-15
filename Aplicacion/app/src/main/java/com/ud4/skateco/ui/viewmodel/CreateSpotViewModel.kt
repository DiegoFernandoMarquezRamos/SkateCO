package com.ud4.skateco.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ud4.skateco.data.location.LocationProvider
import com.ud4.skateco.data.location.LocationResult
import com.ud4.skateco.data.location.toUserMessage
import com.ud4.skateco.data.media.EdgeAiDelegate
import com.ud4.skateco.data.media.EdgeAiSpotFilter
import com.ud4.skateco.data.media.ImagePrivacyProcessor
import com.ud4.skateco.domain.model.ObstacleCatalog
import com.ud4.skateco.domain.repository.SpotRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject

data class CreateSpotUiState(
    val name: String = "",
    val description: String = "",
    val groundState: String = "LISO",
    val selectedObstacles: Set<String> = setOf(ObstacleCatalog.DEFAULT_CODE),
    val localPhotoPath: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isLocating: Boolean = false,
    val locationError: String? = null,
    val isProcessingPhoto: Boolean = false,
    val isSaving: Boolean = false,
    val savedSpotId: String? = null,
    val errorMessage: String? = null
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null
}

@HiltViewModel
class CreateSpotViewModel @Inject constructor(
    private val spotRepository: SpotRepository,
    private val imagePrivacyProcessor: ImagePrivacyProcessor,
    private val edgeAiSpotFilter: EdgeAiSpotFilter,
    private val locationProvider: LocationProvider
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreateSpotUiState())
    val uiState: StateFlow<CreateSpotUiState> = _uiState.asStateFlow()

    fun onNameChanged(name: String) {
        _uiState.update { it.copy(name = name, errorMessage = null) }
    }

    fun onDescriptionChanged(description: String) {
        _uiState.update { it.copy(description = description, errorMessage = null) }
    }

    fun onGroundStateSelected(groundState: String) {
        _uiState.update { it.copy(groundState = groundState) }
    }

    fun onToggleObstacle(obstacleCode: String) {
        _uiState.update { state ->
            val updated = state.selectedObstacles.toMutableSet()
            if (!updated.add(obstacleCode) && updated.size > 1) {
                updated.remove(obstacleCode)
            }
            state.copy(selectedObstacles = updated)
        }
    }

    fun onPhotoPickFailed(message: String) {
        _uiState.update { it.copy(isProcessingPhoto = false, errorMessage = message) }
    }

    fun onPermissionDenied() {
        _uiState.update {
            it.copy(
                isLocating = false,
                locationError = LocationResult.PermissionDenied.toUserMessage()
            )
        }
    }

    fun processPhoto(sourceFile: File, outputFile: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPhoto = true, errorMessage = null) }
            try {
                // Opciones LiteRT sin NNAPI (solo XNNPACK/GPU)
                edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK)

                if (!edgeAiSpotFilter.isAcceptableImage(sourceFile)) {
                    sourceFile.delete()
                    _uiState.update {
                        it.copy(
                            isProcessingPhoto = false,
                            errorMessage = "La imagen parece vacía o no válida. Elige una foto del spot."
                        )
                    }
                    return@launch
                }

                val sanitized = imagePrivacyProcessor.compressToWebpAndStripExif(
                    sourceFile = sourceFile,
                    outputFile = outputFile
                )
                sourceFile.delete()
                _uiState.update {
                    it.copy(isProcessingPhoto = false, localPhotoPath = sanitized.absolutePath)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isProcessingPhoto = false,
                        errorMessage = e.message ?: "Error al procesar la fotografía"
                    )
                }
            }
        }
    }

    /** Lee la ubicación real del dispositivo (rechaza ubicaciones simuladas). */
    fun refreshLocation() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLocating = true, locationError = null) }
            val result = resolveLocation()
            _uiState.update { state ->
                if (result is LocationResult.Success) {
                    state.copy(
                        isLocating = false,
                        latitude = result.latitude,
                        longitude = result.longitude,
                        locationError = null
                    )
                } else {
                    state.copy(
                        isLocating = false,
                        latitude = null,
                        longitude = null,
                        locationError = result.toUserMessage()
                    )
                }
            }
        }
    }

    fun saveSpot(
        latitude: Double? = null,
        longitude: Double? = null
    ) {
        val current = _uiState.value
        if (current.name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "El nombre del spot es obligatorio") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                val coordinates = resolveCoordinates(latitude, longitude, current)
                if (coordinates == null) {
                    _uiState.update { it.copy(isSaving = false) }
                    return@launch
                }

                val obstacleCodes = current.selectedObstacles.toList()
                val created = spotRepository.createSpotOffline(
                    name = current.name.trim(),
                    description = current.description.trim(),
                    groundState = current.groundState,
                    obstacleCode = ObstacleCatalog.encodeCodes(obstacleCodes),
                    obstacleLabel = ObstacleCatalog.encodeLabels(obstacleCodes),
                    latitude = coordinates.first,
                    longitude = coordinates.second,
                    localPhotoPath = current.localPhotoPath
                )
                _uiState.update { it.copy(isSaving = false, savedSpotId = created.id) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = e.message ?: "Error al guardar el spot"
                    )
                }
            }
        }
    }

    /** Devuelve (latitud, longitud) o `null` tras publicar un error claro en la UI. */
    private suspend fun resolveCoordinates(
        explicitLatitude: Double?,
        explicitLongitude: Double?,
        current: CreateSpotUiState
    ): Pair<Double, Double>? {
        if (explicitLatitude != null && explicitLongitude != null) {
            return explicitLatitude to explicitLongitude
        }
        val knownLatitude = current.latitude
        val knownLongitude = current.longitude
        if (knownLatitude != null && knownLongitude != null) {
            return knownLatitude to knownLongitude
        }

        return when (val result = resolveLocation()) {
            is LocationResult.Success -> {
                _uiState.update {
                    it.copy(latitude = result.latitude, longitude = result.longitude, locationError = null)
                }
                result.latitude to result.longitude
            }
            else -> {
                val message = result.toUserMessage()
                _uiState.update { it.copy(locationError = message, errorMessage = message) }
                null
            }
        }
    }

    private suspend fun resolveLocation(): LocationResult =
        try {
            locationProvider.getCurrentLocation()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            LocationResult.Unavailable
        }
}
