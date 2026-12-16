package com.ud4.skateco.ui.viewmodel

import app.cash.turbine.test
import com.ud4.skateco.data.location.LocationProvider
import com.ud4.skateco.data.location.LocationResult
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.model.SyncStatus
import com.ud4.skateco.domain.repository.SpotRepository
import com.ud4.skateco.testutil.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class MapViewModelTest {

    private lateinit var spotRepository: SpotRepository
    private lateinit var locationProvider: LocationProvider
    private lateinit var spotsFlow: MutableStateFlow<List<Spot>>

    @BeforeEach
    fun setUp() {
        spotsFlow = MutableStateFlow(
            listOf(
                Spot(
                    id = "spot-1",
                    name = "Plaza de Colón",
                    description = "Bordillos",
                    obstacleCode = "LEDGE",
                    obstacleLabel = "Bordillo / Cajón",
                    groundState = "LISO",
                    latitude = 40.4253,
                    longitude = -3.6904,
                    rating = 4.8f,
                    validationCount = 42,
                    syncStatus = SyncStatus.SINCRONIZADO
                )
            )
        )
        spotRepository = mockk()
        locationProvider = mockk()
        every { spotRepository.observeSpots(any(), any()) } returns spotsFlow
        coEvery { spotRepository.refreshSpotsInBounds(any()) } returns Result.success(Unit)
        coEvery { locationProvider.getCurrentLocation() } returns LocationResult.Success(40.4168, -3.7038)
    }

    @Test
    fun `camera bounds changes are debounced by 300ms and deduplicated`() = runTest {
        val viewModel = MapViewModel(spotRepository, locationProvider)

        val bounds1 = BoundingBox(-3.72, 40.40, -3.68, 40.44)
        val bounds2 = BoundingBox(-3.73, 40.41, -3.69, 40.45)

        viewModel.onCameraBoundsChanged(bounds1)
        advanceTimeBy(150)
        viewModel.onCameraBoundsChanged(bounds2)
        advanceTimeBy(299)
        coVerify(exactly = 0) { spotRepository.refreshSpotsInBounds(any()) }

        advanceTimeBy(2)
        advanceUntilIdle()
        coVerify(exactly = 1) { spotRepository.refreshSpotsInBounds(bounds2) }

        // Duplicate bounds2 should be ignored by distinctUntilChanged
        viewModel.onCameraBoundsChanged(bounds2)
        advanceTimeBy(350)
        advanceUntilIdle()
        coVerify(exactly = 1) { spotRepository.refreshSpotsInBounds(bounds2) }
    }

    @Test
    fun `uiState emits offline flag when refresh fails and keeps Room spots`() = runTest {
        coEvery { spotRepository.refreshSpotsInBounds(any()) } returns Result.failure(IllegalStateException("Offline"))
        val viewModel = MapViewModel(spotRepository, locationProvider)

        viewModel.uiState.test {
            val initial = awaitItem()
            assertEquals(0, initial.spots.size)

            val populated = awaitItem()
            assertEquals(1, populated.spots.size)

            viewModel.onCameraBoundsChanged(BoundingBox(-3.75, 40.39, -3.65, 40.45))
            advanceTimeBy(350)
            advanceUntilIdle()

            val latest = expectMostRecentItem()
            assertTrue(latest.isOffline)
            assertEquals(1, latest.spots.size)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `onMyLocationClick emits centerRequest for real GPS and rejects mock locations`() = runTest {
        val viewModel = MapViewModel(spotRepository, locationProvider)

        viewModel.uiState.test {
            awaitItem()
            viewModel.onMyLocationClick()
            advanceUntilIdle()
            val centered = expectMostRecentItem()
            assertNotNull(centered.centerRequest)
            assertEquals(40.4168, centered.centerRequest!!.latitude)
            assertEquals(-3.7038, centered.centerRequest!!.longitude)

            viewModel.onCenterRequestConsumed()
            coEvery { locationProvider.getCurrentLocation() } returns LocationResult.MockLocationRejected
            viewModel.onMyLocationClick()
            advanceUntilIdle()

            val rejected = expectMostRecentItem()
            assertNull(rejected.centerRequest)
            assertNotNull(rejected.locationMessage)
            assertTrue(rejected.locationMessage!!.contains("simulada", ignoreCase = true))
            cancelAndIgnoreRemainingEvents()
        }
    }
}
