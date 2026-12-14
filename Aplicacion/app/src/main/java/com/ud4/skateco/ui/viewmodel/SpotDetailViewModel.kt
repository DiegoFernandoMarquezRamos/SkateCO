package com.ud4.skateco.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ud4.skateco.data.remote.NetworkMonitor
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.repository.SpotRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class SpotDetailUiState(
    val spot: Spot? = null,
    val isOnline: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SpotDetailViewModel @Inject constructor(
    private val spotRepository: SpotRepository,
    private val networkMonitor: NetworkMonitor
) : ViewModel() {

    private val spotIdFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SpotDetailUiState> = spotIdFlow
        .filterNotNull()
        .flatMapLatest { id ->
            spotRepository.observeSpotById(id).map { spot ->
                SpotDetailUiState(
                    spot = spot,
                    isOnline = networkMonitor.isConnected()
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SpotDetailUiState(isOnline = networkMonitor.isConnected())
        )

    fun loadSpot(spotId: String) {
        spotIdFlow.value = spotId
    }
}
