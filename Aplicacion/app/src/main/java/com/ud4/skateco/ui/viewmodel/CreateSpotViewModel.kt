package com.ud4.skateco.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ud4.skateco.data.media.EdgeAiDelegate
import com.ud4.skateco.data.media.EdgeAiSpotFilter
import com.ud4.skateco.data.media.ImagePrivacyProcessor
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
    val selectedObstacles: Set<String> = setOf("LEDGE"),
    val localPhotoPath: String? = null,
    val isProcessingPhoto: Boolean = false,
    val isSaving: Boolean = false,
    val savedSpotId: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class CreateSpotViewModel @Inject constructor(
    private val spotRepository: SpotRepository,
    private val imagePrivacyProcessor: ImagePrivacyProcessor,
    private val edgeAiSpotFilter: EdgeAiSpotFilter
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

    fun processPhoto(sourceFile: File, outputFile: File) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessingPhoto = true, errorMessage = null) }
            try {
                // Prepara opciones LiteRT sin NNAPI (solo XNNPACK/GPU)
                edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK)
                val sanitized = imagePrivacyProcessor.compressToWebpAndStripExif(
                    sourceFile = sourceFile,
                    outputFile = outputFile
                )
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

    fun saveSpot(
        latitude: Double = 40.4168,
        longitude: Double = -3.7038
    ) {
        val current = _uiState.value
        if (current.name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "El nombre del spot es obligatorio") }
            return
        }

        val primaryObstacle = current.selectedObstacles.firstOrNull() ?: "LEDGE"
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            try {
                val created = spotRepository.createSpotOffline(
                    name = current.name.trim(),
                    description = current.description.trim(),
                    groundState = current.groundState,
                    obstacleCode = primaryObstacle,
                    obstacleLabel = obstacleLabelFor(primaryObstacle),
                    latitude = latitude,
                    longitude = longitude,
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

    private fun obstacleLabelFor(code: String): String = when (code) {
        "LEDGE" -> "Bordillo / Cajón"
        "STAIRS" -> "Escaleras"
        "HANDRAIL" -> "Barandilla"
        "MANUAL_PAD" -> "Manual Pad"
        "BANK" -> "Plano Inclinado"
        "GAP" -> "Gap / Salto"
        "BOWL" -> "Bowl / Transición"
        else -> code
    }
}
