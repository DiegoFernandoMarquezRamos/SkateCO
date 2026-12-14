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
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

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
    fun `continueAsGuest sets GUEST role and emits isGuest`() = runTest {
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)

        viewModel.continueAsGuest()

        assertTrue(viewModel.uiState.value.isGuest)
        assertEquals(UserRole.GUEST, sessionManager.sessionState.value.role)
    }

    @Test
    fun `signIn rethrows CancellationException`() = runTest {
        every { networkMonitor.isConnected() } returns true
        coEvery { apiService.login(any()) } throws CancellationException("Job cancelled")
        val viewModel = LoginViewModel(apiService, networkMonitor, sessionManager)

        viewModel.onEmailChanged("skater@skateco.es")
        viewModel.onPasswordChanged("secret123")
        viewModel.signIn()
        advanceUntilIdle()

        // CancellationException must not be converted into an errorMessage
        assertEquals(null, viewModel.uiState.value.errorMessage)
    }
}
