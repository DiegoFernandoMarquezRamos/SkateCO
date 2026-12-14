package com.ud4.skateco.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ud4.skateco.data.remote.LoginRequest
import com.ud4.skateco.data.remote.NetworkMonitor
import com.ud4.skateco.data.remote.RegisterRequest
import com.ud4.skateco.data.remote.SkateCOApiService
import com.ud4.skateco.data.session.SessionManager
import com.ud4.skateco.domain.model.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val email: String = "skater@email.com",
    val password: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val authenticatedRole: UserRole? = null,
    val isGuest: Boolean = false
) {
    val isEmailValid: Boolean
        get() = email.contains("@") && email.contains(".")
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val apiService: SkateCOApiService,
    private val networkMonitor: NetworkMonitor,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onEmailChanged(email: String) {
        _uiState.update { it.copy(email = email, errorMessage = null) }
    }

    fun onPasswordChanged(password: String) {
        _uiState.update { it.copy(password = password, errorMessage = null) }
    }

    fun signIn() {
        val current = _uiState.value
        if (!current.isEmailValid || current.password.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Introduce un email y contraseña válidos") }
            return
        }
        if (!networkMonitor.isConnected()) {
            _uiState.update {
                it.copy(errorMessage = "Sin conexión a Internet. Conéctate para iniciar sesión")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val response = apiService.login(
                    LoginRequest(email = current.email.trim(), password = current.password)
                )
                val role = UserRole.fromApiRole(response.role)
                sessionManager.setAuthenticatedSession(
                    token = response.token,
                    role = role,
                    email = response.email ?: current.email.trim()
                )
                _uiState.update {
                    it.copy(isLoading = false, authenticatedRole = role, isGuest = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Error al iniciar sesión"
                    )
                }
            }
        }
    }

    fun register(username: String) {
        val current = _uiState.value
        if (!networkMonitor.isConnected()) {
            _uiState.update {
                it.copy(errorMessage = "Sin conexión a Internet. Conéctate para registrarte")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val response = apiService.register(
                    RegisterRequest(
                        username = username.trim(),
                        email = current.email.trim(),
                        password = current.password
                    )
                )
                val role = UserRole.fromApiRole(response.role)
                sessionManager.setAuthenticatedSession(
                    token = response.token,
                    role = role,
                    email = response.email ?: current.email.trim()
                )
                _uiState.update {
                    it.copy(isLoading = false, authenticatedRole = role, isGuest = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = e.message ?: "Error al registrar usuario"
                    )
                }
            }
        }
    }

    fun continueAsGuest() {
        sessionManager.continueAsGuest()
        _uiState.update {
            it.copy(
                errorMessage = null,
                authenticatedRole = UserRole.GUEST,
                isGuest = true
            )
        }
    }
}
