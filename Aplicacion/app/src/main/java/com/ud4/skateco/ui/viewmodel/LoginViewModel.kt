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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import javax.inject.Inject

enum class AuthMode {
    SIGN_IN,
    REGISTER
}

@Serializable
private data class ApiErrorResponse(
    val error: String? = null,
    val message: String? = null
)

data class LoginUiState(
    val mode: AuthMode = AuthMode.SIGN_IN,
    val username: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val authenticatedRole: UserRole? = null,
    val isGuest: Boolean = false
) {
    val isEmailValid: Boolean
        get() = email.trim().let { trimmed ->
            val atIndex = trimmed.indexOf('@')
            atIndex > 0 &&
                trimmed.indexOf('.', atIndex + 1) > atIndex + 1 &&
                !trimmed.endsWith('.') &&
                !trimmed.contains(' ')
        }

    val isUsernameValid: Boolean
        get() = username.trim().length in 3..30

    val isPasswordValidForRegister: Boolean
        get() = password.length in 8..100

    val passwordsMatch: Boolean
        get() = password.isNotEmpty() && password == confirmPassword

    val canSubmit: Boolean
        get() = !isLoading && when (mode) {
            AuthMode.SIGN_IN -> isEmailValid && password.isNotBlank()
            AuthMode.REGISTER -> isUsernameValid && isEmailValid && isPasswordValidForRegister && passwordsMatch
        }
}

@HiltViewModel
class LoginViewModel @Inject constructor(
    private val apiService: SkateCOApiService,
    private val networkMonitor: NetworkMonitor,
    private val sessionManager: SessionManager
) : ViewModel() {

    private val errorJson = Json { ignoreUnknownKeys = true }

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    fun onModeChanged(mode: AuthMode) {
        if (_uiState.value.isLoading || _uiState.value.mode == mode) return
        _uiState.update {
            it.copy(
                mode = mode,
                errorMessage = null
            )
        }
    }

    fun onUsernameChanged(username: String) {
        _uiState.update { it.copy(username = username, errorMessage = null) }
    }

    fun onEmailChanged(email: String) {
        _uiState.update { it.copy(email = email, errorMessage = null) }
    }

    fun onPasswordChanged(password: String) {
        _uiState.update { it.copy(password = password, errorMessage = null) }
    }

    fun onConfirmPasswordChanged(confirmPassword: String) {
        _uiState.update { it.copy(confirmPassword = confirmPassword, errorMessage = null) }
    }

    fun submit() {
        when (_uiState.value.mode) {
            AuthMode.SIGN_IN -> signIn()
            AuthMode.REGISTER -> register()
        }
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
                val role = UserRole.fromApiRole(response.user.rol)
                sessionManager.setAuthenticatedSession(
                    token = response.token,
                    role = role,
                    email = response.user.email
                )
                _uiState.update {
                    it.copy(isLoading = false, authenticatedRole = role, isGuest = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (he: HttpException) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = parseHttpError(he))
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "No se pudo conectar con el servidor. Inténtalo de nuevo."
                    )
                }
            }
        }
    }

    fun register(usernameOverride: String? = null) {
        val current = _uiState.value
        val trimmedUsername = (usernameOverride ?: current.username).trim()
        val trimmedEmail = current.email.trim()

        val validationError = when {
            trimmedUsername.length !in 3..30 -> "El nombre de usuario debe tener entre 3 y 30 caracteres"
            !current.isEmailValid -> "Introduce un correo electrónico válido"
            current.password.length < 8 -> "La contraseña debe tener al menos 8 caracteres"
            usernameOverride == null && current.password != current.confirmPassword -> "Las contraseñas no coinciden"
            else -> null
        }
        if (validationError != null) {
            _uiState.update { it.copy(errorMessage = validationError) }
            return
        }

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
                        username = trimmedUsername,
                        email = trimmedEmail,
                        password = current.password
                    )
                )
                val role = UserRole.fromApiRole(response.user.rol)
                sessionManager.setAuthenticatedSession(
                    token = response.token,
                    role = role,
                    email = response.user.email
                )
                _uiState.update {
                    it.copy(isLoading = false, authenticatedRole = role, isGuest = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (he: HttpException) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = parseHttpError(he))
                }
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        errorMessage = "No se pudo conectar con el servidor. Inténtalo de nuevo."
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

    private fun parseHttpError(exception: HttpException): String {
        val rawBody = runCatching { exception.response()?.errorBody()?.string() }.getOrNull()
        val parsedMessage = rawBody?.takeIf { it.isNotBlank() }?.let { body ->
            runCatching { errorJson.decodeFromString<ApiErrorResponse>(body).message }.getOrNull()
        }
        if (!parsedMessage.isNullOrBlank()) {
            return parsedMessage
        }
        return when (exception.code()) {
            400 -> "Datos inválidos. Revisa los campos introducidos."
            401 -> "Credenciales inválidas"
            409 -> "El correo electrónico o nombre de usuario ya está en uso"
            423 -> "Cuenta bloqueada temporalmente por demasiados intentos fallidos"
            else -> "Error del servidor (${exception.code()})"
        }
    }
}
