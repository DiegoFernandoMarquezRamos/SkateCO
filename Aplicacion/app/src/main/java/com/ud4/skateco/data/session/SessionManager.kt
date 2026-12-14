package com.ud4.skateco.data.session

import com.ud4.skateco.domain.model.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

data class SessionState(
    val token: String? = null,
    val role: UserRole = UserRole.GUEST,
    val email: String? = null
) {
    val isAuthenticated: Boolean
        get() = !token.isNullOrBlank() && role != UserRole.GUEST
}

@Singleton
class SessionManager @Inject constructor() {

    private val _sessionState = MutableStateFlow(SessionState())
    val sessionState: StateFlow<SessionState> = _sessionState.asStateFlow()

    val currentToken: String?
        get() = _sessionState.value.token

    fun setAuthenticatedSession(token: String, role: UserRole, email: String) {
        _sessionState.value = SessionState(
            token = token,
            role = role,
            email = email
        )
    }

    fun continueAsGuest() {
        _sessionState.value = SessionState(
            token = null,
            role = UserRole.GUEST,
            email = null
        )
    }

    fun clearSession() {
        _sessionState.value = SessionState()
    }
}
