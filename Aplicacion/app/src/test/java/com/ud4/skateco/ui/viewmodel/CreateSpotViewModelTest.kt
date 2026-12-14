package com.ud4.skateco.ui.viewmodel

import app.cash.turbine.test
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

    @BeforeEach
    fun setUp() {
        spotRepository = mockk()
        imagePrivacyProcessor = mockk()
        edgeAiSpotFilter = mockk()
    }

    @Test
    fun `saveSpot creates offline spot with client UUID and emits savedSpotId`() = runTest {
        val generatedId = UUID.randomUUID().toString()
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
            obstacleCode = "LEDGE",
            obstacleLabel = "Bordillo / Cajón",
            groundState = "LISO",
            latitude = 40.42,
            longitude = -3.70,
            rating = 0f,
            validationCount = 0,
            syncStatus = SyncStatus.PENDIENTE_SYNC
        )

        val viewModel = CreateSpotViewModel(spotRepository, imagePrivacyProcessor, edgeAiSpotFilter)
        viewModel.onNameChanged("Plaza DIY")
        viewModel.onDescriptionChanged("Suelo liso")

        viewModel.uiState.test {
            awaitItem()
            viewModel.saveSpot(latitude = 40.42, longitude = -3.70)
            advanceUntilIdle()
            val latest = expectMostRecentItem()
            assertEquals(generatedId, latest.savedSpotId)
            cancelAndIgnoreRemainingEvents()
        }

        coVerify(exactly = 1) {
            spotRepository.createSpotOffline(
                name = "Plaza DIY",
                description = "Suelo liso",
                groundState = "LISO",
                obstacleCode = "LEDGE",
                obstacleLabel = "Bordillo / Cajón",
                latitude = 40.42,
                longitude = -3.70,
                localPhotoPath = null
            )
        }
    }

    @Test
    fun `processPhoto uses XNNPACK delegate and strips EXIF to WebP`() = runTest {
        val src = File("raw.jpg")
        val out = File("clean.webp")
        every { edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK) } returns mockk(relaxed = true)
        coEvery { imagePrivacyProcessor.compressToWebpAndStripExif(src, out) } returns out

        val viewModel = CreateSpotViewModel(spotRepository, imagePrivacyProcessor, edgeAiSpotFilter)
        viewModel.processPhoto(src, out)
        advanceUntilIdle()

        verify(exactly = 1) { edgeAiSpotFilter.createInterpreterOptions(EdgeAiDelegate.XNNPACK) }
        assertEquals(out.absolutePath, viewModel.uiState.value.localPhotoPath)
    }

    @Test
    fun `saveSpot rethrows CancellationException without swallowing it`() = runTest {
        coEvery {
            spotRepository.createSpotOffline(any(), any(), any(), any(), any(), any(), any(), any())
        } throws CancellationException("Cancelled")

        val viewModel = CreateSpotViewModel(spotRepository, imagePrivacyProcessor, edgeAiSpotFilter)
        viewModel.onNameChanged("Plaza Cancel")
        viewModel.saveSpot()
        advanceUntilIdle()

        assertEquals(null, viewModel.uiState.value.errorMessage)
    }
}
