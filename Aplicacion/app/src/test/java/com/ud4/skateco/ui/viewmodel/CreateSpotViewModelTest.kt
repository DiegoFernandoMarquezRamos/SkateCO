package com.ud4.skateco.ui.viewmodel

import app.cash.turbine.test
import com.ud4.skateco.data.location.LocationProvider
import com.ud4.skateco.data.location.LocationResult
import com.ud4.skateco.data.media.EdgeAiDelegate
import com.ud4.skateco.data.media.EdgeAiSpotFilter
import com.ud4.skateco.data.media.ImagePrivacyProcessor
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.model.SyncStatus
import com.ud4.skateco.domain.repository.SpotRepository
import com.ud4.skateco.testutil.MainDispatcherExtension
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import java.io.File
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class CreateSpotViewModelTest {

    private lateinit var spotRepository: SpotRepository
    private lateinit var imagePrivacyProcessor: ImagePrivacyProcessor
    private lateinit var edgeAiSpotFilter: EdgeAiSpotFilter
    private lateinit var locationProvider: LocationProvider

    @BeforeEach
    fun setUp() {
        spotRepository = mockk()
        imagePrivacyProcessor = mockk()
        edgeAiSpotFilter = mockk()
        locationProvider = mockk()
    }

    @Test
    fun `saveSpot uses real GPS coordinates and encodes multiple selected obstacles`() = runTest {
        val generatedId = UUID.randomUUID().toString()
        coEvery { locationProvider.getCurrentLocation() } returns LocationResult.Success(40.4253, -3.6904)
        coEvery {
            spotRepository.createSpotOffline(
                name = any(),
                description = any(),
                groundState = any(),
                obstacleCode = any(),
                obstacleLabel = any(),
                latitude = any(),
                longitude = any(),
                localPhotoPath = any()
            )
        } returns Spot(
            id = generatedId,
            name = "Plaza DIY",
            description = "Suelo liso",
            obstacleCode = "LEDGE,STAIRS",
            obstacleLabel = "Bordillo / Cajón · Escaleras",
            groundState = "LISO",
            latitude = 40.4253,
            longitude = -3.6904,
            rating = 0f,
            validationCount = 0,
            syncStatus = SyncStatus.PENDIENTE_SYNC
        )

        val viewModel = CreateSpotViewModel(
            spotRepository,
            imagePrivacyProcessor,
            edgeAiSpotFilter,
            locationProvider
        )
        viewModel.onNameChanged("Plaza DIY")
        viewModel.onDescriptionChanged("Suelo liso")
        viewModel.onToggleObstacle("STAIRS")

        viewModel.uiState.test {
            awaitItem()
            viewModel.saveSpot()
            advanceUntilIdle()
            val latest = expectMostRecentItem()
            assertEquals(generatedId, latest.savedSpotId)
            assertEquals(40.4253, latest.latitude)
            assertEquals(-3.6904, latest.longitude)
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 1) {
            spotRepository.createSpotOffline(
                name = "Plaza DIY",
                description = "Suelo liso",
                groundState = "LISO",
                obstacleCode = "LEDGE,STAIRS",
                obstacleLabel = "Bordillo / Cajón · Escaleras",
                latitude = 40.4253,
                longitude = -3.6904,
                localPhotoPath = null
            )
        }
    }

    @Test
    fun `saveSpot rejects mock location and never persists spot with fake coordinates`() = runTest {
        coEvery { locationProvider.getCurrentLocation() } returns LocationResult.MockLocationRejected

        val viewModel = CreateSpotViewModel(
            spotRepository,
            imagePrivacyProcessor,
            edgeAiSpotFilter,
            locationProvider
        )
        viewModel.onNameChanged("Spot Spoofed")
        viewModel.saveSpot()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.savedSpotId)
        assertNotNull(viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.errorMessage!!.contains("simulada", ignoreCase = true))
        coVerify(exactly = 0) {
            spotRepository.createSpotOffline(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `processPhoto uses XNNPACK delegate, validates with EdgeAiSpotFilter, and strips EXIF to WebP`() = runTest {
        val src = File("raw.jpg")
        val out = File("clean.webp")
        every { edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK) } returns mockk(relaxed = true)
        coEvery { edgeAiSpotFilter.isAcceptableImage(src) } returns true
        coEvery { imagePrivacyProcessor.compressToWebpAndStripExif(src, out) } returns out

        val viewModel = CreateSpotViewModel(
            spotRepository,
            imagePrivacyProcessor,
            edgeAiSpotFilter,
            locationProvider
        )
        viewModel.processPhoto(src, out)
        advanceUntilIdle()

        verify(exactly = 1) { edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK) }
        coVerify(exactly = 1) { edgeAiSpotFilter.isAcceptableImage(src) }
        assertEquals(out.absolutePath, viewModel.uiState.value.localPhotoPath)
        assertNull(viewModel.uiState.value.errorMessage)
    }

    @Test
    fun `processPhoto rejects black or invalid image when EdgeAiSpotFilter fails`() = runTest {
        val src = File("black.jpg")
        val out = File("clean.webp")
        every { edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK) } returns mockk(relaxed = true)
        coEvery { edgeAiSpotFilter.isAcceptableImage(src) } returns false

        val viewModel = CreateSpotViewModel(
            spotRepository,
            imagePrivacyProcessor,
            edgeAiSpotFilter,
            locationProvider
        )
        viewModel.processPhoto(src, out)
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.localPhotoPath)
        assertNotNull(viewModel.uiState.value.errorMessage)
        coVerify(exactly = 0) { imagePrivacyProcessor.compressToWebpAndStripExif(any(), any(), any(), any()) }
    }

    @Test
    fun `saveSpot and processPhoto rethrow CancellationException without swallowing it`() = runTest {
        coEvery { locationProvider.getCurrentLocation() } returns LocationResult.Success(40.42, -3.70)
        coEvery {
            spotRepository.createSpotOffline(any(), any(), any(), any(), any(), any(), any(), any())
        } throws CancellationException("Cancelled")
        every { edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK) } returns mockk(relaxed = true)
        coEvery { edgeAiSpotFilter.isAcceptableImage(any()) } throws CancellationException("Photo cancelled")

        val viewModel = CreateSpotViewModel(
            spotRepository,
            imagePrivacyProcessor,
            edgeAiSpotFilter,
            locationProvider
        )
        viewModel.onNameChanged("Plaza Cancel")
        viewModel.saveSpot()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)

        viewModel.processPhoto(File("raw.jpg"), File("out.webp"))
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)
    }
}
