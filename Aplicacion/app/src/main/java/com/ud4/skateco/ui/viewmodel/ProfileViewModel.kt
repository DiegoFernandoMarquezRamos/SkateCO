package com.ud4.skateco.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ud4.skateco.data.session.SessionManager
import com.ud4.skateco.data.session.SessionState
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.repository.SpotRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class ProfileUiState(
    val session: SessionState = SessionState(),
    val userSpots: List<Spot> = emptyList()
)

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val sessionManager: SessionManager,
    spotRepository: SpotRepository
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        sessionManager.sessionState,
        spotRepository.observeSpots()
    ) { session, spots ->
        ProfileUiState(
            session = session,
            userSpots = spots
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState()
    )

    fun signOut() {
        sessionManager.clearSession()
    }
}
