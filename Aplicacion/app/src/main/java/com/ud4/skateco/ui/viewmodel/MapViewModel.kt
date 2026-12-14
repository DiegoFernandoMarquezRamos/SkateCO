package com.ud4.skateco.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.repository.SpotRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MapUiState(
    val searchQuery: String = "",
    val selectedObstacle: String = "ALL",
    val spots: List<Spot> = emptyList(),
    val selectedSpotId: String? = null,
    val isOffline: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null
) {
    val selectedSpot: Spot?
        get() = spots.firstOrNull { it.id == selectedSpotId } ?: spots.firstOrNull()
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class MapViewModel @Inject constructor(
    private val spotRepository: SpotRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val selectedObstacle = MutableStateFlow("ALL")
    private val selectedSpotId = MutableStateFlow<String?>(null)
    private val cameraBounds = MutableStateFlow<BoundingBox?>(null)
    private val syncFeedback = MutableStateFlow<Triple<Boolean, Boolean, String?>>(
        Triple(false, false, null)
    )

    private val filteredSpotsFlow = combine(searchQuery, selectedObstacle) { query, obstacle ->
        query to obstacle
    }.flatMapLatest { (query, obstacle) ->
        spotRepository.observeSpots(query = query, obstacleCode = obstacle)
    }

    val uiState: StateFlow<MapUiState> = combine(
        searchQuery,
        selectedObstacle,
        filteredSpotsFlow,
        selectedSpotId,
        syncFeedback
    ) { query, obstacle, spots, selectedId, (isOffline, isRefreshing, error) ->
        MapUiState(
            searchQuery = query,
            selectedObstacle = obstacle,
            spots = spots,
            selectedSpotId = selectedId,
            isOffline = isOffline,
            isRefreshing = isRefreshing,
            errorMessage = error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MapUiState()
    )

    init {
        cameraBounds
            .filterNotNull()
            .debounce(CAMERA_DEBOUNCE_MS)
            .distinctUntilChanged()
            .flatMapLatest { bounds ->
                flow {
                    syncFeedback.value = Triple(false, true, null)
                    val result = spotRepository.refreshSpotsInBounds(bounds)
                    emit(result)
                }
            }
            .onEach { result ->
                result.fold(
                    onSuccess = {
                        syncFeedback.value = Triple(false, false, null)
                    },
                    onFailure = { error ->
                        syncFeedback.value = Triple(true, false, error.message)
                    }
                )
            }
            .launchIn(viewModelScope)
    }

    fun onSearchQueryChanged(query: String) {
        searchQuery.value = query
    }

    fun onObstacleSelected(obstacleCode: String) {
        selectedObstacle.value = obstacleCode
    }

    fun onSpotSelected(spotId: String) {
        selectedSpotId.value = spotId
    }

    fun onCameraBoundsChanged(bounds: BoundingBox) {
        cameraBounds.value = bounds
    }

    fun createSpotOffline(
        name: String,
        description: String,
        groundState: String,
        obstacleCode: String,
        obstacleLabel: String,
        latitude: Double,
        longitude: Double,
        localPhotoPath: String? = null
    ) {
        viewModelScope.launch {
            val created = spotRepository.createSpotOffline(
                name = name,
                description = description,
                groundState = groundState,
                obstacleCode = obstacleCode,
                obstacleLabel = obstacleLabel,
                latitude = latitude,
                longitude = longitude,
                localPhotoPath = localPhotoPath
            )
            selectedSpotId.value = created.id
        }
    }

    companion object {
        const val CAMERA_DEBOUNCE_MS = 300L
    }
}
