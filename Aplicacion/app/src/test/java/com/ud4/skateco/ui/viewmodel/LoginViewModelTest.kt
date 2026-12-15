package com.ud4.skateco.ui.viewmodel

import app.cash.turbine.test
import com.ud4.skateco.data.remote.AuthResponse
import com.ud4.skateco.data.remote.AuthUserDto
import com.ud4.skateco.data.remote.NetworkMonitor
import com.ud4.skateco.data.remote.SkateCOApiService
import com.ud4.skateco.data.session.SessionManager
import com.ud4.skateco.domain.model.UserRole
import com.ud4.skateco.testutil.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class LoginViewModelTest {

    private lateinit var apiService: SkateCOApiService
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var sessionManager: SessionManager

    @BeforeEach
    fun setUp() {
        apiService = mockk()
        networkMonitor = mockk()
        sessionManager = SessionManager()
    }

    @Test
    fun `initial email is empty and mode defaults to SIGN_IN`() {
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)
        assertEquals("", viewModel.uiState.value.email)
        assertEquals(AuthMode.SIGN_IN, viewModel.uiState.value.mode)
        assertFalse(viewModel.uiState.value.canSubmit)
    }

    @Test
    fun `signIn when offline shows error without calling API`() = runTest {
        every { networkMonitor.isConnected() } returns false
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)

        viewModel.onEmailChanged("skater@skateco.es")
        viewModel.onPasswordChanged("secret123")

        viewModel.uiState.test {
            awaitItem()
            viewModel.signIn()
            val errorState = awaitItem()
            assertNotNull(errorState.errorMessage)
            assertTrue(errorState.errorMessage!!.contains("Sin conexión"))
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 0) { apiService.login(any()) }
    }

    @Test
    fun `signIn when online authenticates and stores JWT role in SessionManager`() = runTest {
        every { networkMonitor.isConnected() } returns true
        coEvery { apiService.login(any()) } returns AuthResponse(
            token = "jwt-token-123",
            tokenType = "Bearer",
            expiresInMs = 86_400_000L,
            user = AuthUserDto(
                id = "user-uuid-1",
                username = "admin_sco",
                email = "admin@skateco.es",
                rol = "ADMIN"
            )
        )
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)

        viewModel.onEmailChanged("admin@skateco.es")
        viewModel.onPasswordChanged("adminPass!")
        viewModel.signIn()
        advanceUntilIdle()

        assertEquals(UserRole.ADMIN, viewModel.uiState.value.authenticatedRole)
        assertEquals("jwt-token-123", sessionManager.currentToken)
        assertEquals(UserRole.ADMIN, sessionManager.sessionState.value.role)
    }

    @Test
    fun `signIn parses 423 Locked JSON message from backend`() = runTest {
        every { networkMonitor.isConnected() } returns true
        val body = """{"error":"ACCOUNT_LOCKED","message":"Cuenta bloqueada temporalmente por demasiados intentos fallidos"}"""
            .toResponseBody("application/json".toMediaType())
        coEvery { apiService.login(any()) } throws HttpException(Response.error<AuthResponse>(423, body))

        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)
        viewModel.onEmailChanged("skater@skateco.es")
        viewModel.onPasswordChanged("Password123!")
        viewModel.signIn()
        advanceUntilIdle()

        assertEquals(
            "Cuenta bloqueada temporalmente por demasiados intentos fallidos",
            viewModel.uiState.value.errorMessage
        )
    }

    @Test
    fun `register validates username, password length and confirmation locally without calling API`() = runTest {
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)
        viewModel.onModeChanged(AuthMode.REGISTER)
        viewModel.onUsernameChanged("ab")
        viewModel.onEmailChanged("skater@skateco.es")
        viewModel.onPasswordChanged("short")
        viewModel.onConfirmPasswordChanged("mismatch")

        viewModel.register()
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("3 y 30"))

        viewModel.onUsernameChanged("skater_madrid")
        viewModel.register()
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("8 caracteres"))

        viewModel.onPasswordChanged("Password123!")
        viewModel.register()
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("no coinciden"))

        coVerify(exactly = 0) { apiService.register(any()) }
    }

    @Test
    fun `register when offline shows error without calling API`() = runTest {
        every { networkMonitor.isConnected() } returns false
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)
        viewModel.onModeChanged(AuthMode.REGISTER)
        viewModel.onUsernameChanged("skater_madrid")
        viewModel.onEmailChanged("skater@skateco.es")
        viewModel.onPasswordChanged("Password123!")
        viewModel.onConfirmPasswordChanged("Password123!")

        viewModel.uiState.test {
            awaitItem()
            viewModel.register()
            val errorState = awaitItem()
            assertTrue(errorState.errorMessage!!.contains("Sin conexión"))
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 0) { apiService.register(any()) }
    }

    @Test
    fun `register parses 409 Conflict JSON message from ApiExceptionHandler`() = runTest {
        every { networkMonitor.isConnected() } returns true
        val body = """{"error":"CONFLICT","message":"El email ya está registrado"}"""
            .toResponseBody("application/json".toMediaType())
        coEvery { apiService.register(any()) } throws HttpException(Response.error<AuthResponse>(409, body))

        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)
        viewModel.onModeChanged(AuthMode.REGISTER)
        viewModel.onUsernameChanged("skater_madrid")
        viewModel.onEmailChanged("dup@skateco.es")
        viewModel.onPasswordChanged("Password123!")
        viewModel.onConfirmPasswordChanged("Password123!")

        viewModel.submit()
        advanceUntilIdle()

        assertEquals("El email ya está registrado", viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isLoading)
    }

    @Test
    fun `register success authenticates as USER and stores JWT in SessionManager`() = runTest {
        every { networkMonitor.isConnected() } returns true
        coEvery { apiService.register(any()) } returns AuthResponse(
            token = "jwt-register-token",
            tokenType = "Bearer",
            expiresInMs = 86_400_000L,
            user = AuthUserDto(
                id = "user-uuid-2",
                username = "skater_madrid",
                email = "nuevo@skateco.es",
                rol = "USER"
            )
        )

        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)
        viewModel.onModeChanged(AuthMode.REGISTER)
        viewModel.onUsernameChanged("skater_madrid")
        viewModel.onEmailChanged("nuevo@skateco.es")
        viewModel.onPasswordChanged("Password123!")
        viewModel.onConfirmPasswordChanged("Password123!")

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(UserRole.USER, viewModel.uiState.value.authenticatedRole)
        assertEquals("jwt-register-token", sessionManager.currentToken)
        assertEquals(UserRole.USER, sessionManager.sessionState.value.role)
        assertEquals("nuevo@skateco.es", sessionManager.sessionState.value.email)
    }

    @Test
    fun `continueAsGuest sets GUEST role and emits isGuest`() = runTest {
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)

        viewModel.continueAsGuest()

        assertTrue(viewModel.uiState.value.isGuest)
        assertEquals(UserRole.GUEST, sessionManager.sessionState.value.role)
    }

    @Test
    fun `signIn and register rethrow CancellationException without swallowing it`() = runTest {
        every { networkMonitor.isConnected() } returns true
        coEvery { apiService.login(any()) } throws CancellationException("Login cancelled")
        coEvery { apiService.register(any()) } throws CancellationException("Register cancelled")
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)

        viewModel.onEmailChanged("skater@skateco.es")
        viewModel.onPasswordChanged("Password123!")
        viewModel.signIn()
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.errorMessage)

        viewModel.onModeChanged(AuthMode.REGISTER)
        viewModel.onUsernameChanged("skater_cancel")
        viewModel.onConfirmPasswordChanged("Password123!")
        viewModel.register()
        advanceUntilIdle()
        assertEquals(null, viewModel.uiState.value.errorMessage)
    }
}
