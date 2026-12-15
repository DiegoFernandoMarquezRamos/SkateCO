package com.ud4.skateco.data.remote

import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.SyncStatus
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class SpotRemoteDataSourceTest {

    private lateinit var apiService: SkateCOApiService
    private lateinit var networkMonitor: NetworkMonitor
    private lateinit var s3DirectUploader: S3DirectUploader
    private lateinit var dataSource: DefaultSpotRemoteDataSource

    @BeforeEach
    fun setUp() {
        apiService = mockk()
        networkMonitor = mockk()
        s3DirectUploader = mockk()
        dataSource = DefaultSpotRemoteDataSource(apiService, networkMonitor, s3DirectUploader)
    }

    @Test
    fun `SpotDto maps backend contract fields to SpotEntity`() {
        val dto = SpotDto(
            id = "b2f1c9a0-3c4e-4d5a-8e1f-1234567890ab",
            nombre = "Plaza de Colón",
            descripcion = "Bordillos de granito",
            estadoSuelo = "LISO",
            estado = "PUBLICADO",
            longitud = -3.69,
            latitud = 40.425,
            obstaculos = listOf(
                ObstaculoSpotDto(
                    id = "obs-1",
                    codigo = "LEDGE",
                    nombreEs = "Bordillo / Cajón",
                    detalles = "40cm"
                )
            ),
            fotos = listOf(
                FotoSpotDto(
                    id = "foto-1",
                    objectKey = "spots/b2f1c9a0/photo1.webp",
                    url = "http://localhost:4566/skateco-spots/spots/b2f1c9a0/photo1.webp?X-Amz-Signature=abc",
                    formato = "image/webp",
                    pesoBytes = 145230
                )
            ),
            votosPositivos = 12
        )

        val entity = dto.toEntity(now = 999L)
        assertEquals("Plaza de Colón", entity.name)
        assertEquals("LEDGE", entity.obstacleCode)
        assertEquals("Bordillo / Cajón", entity.obstacleLabel)
        assertEquals("LISO", entity.groundState)
        assertEquals(-3.69, entity.longitude)
        assertEquals(40.425, entity.latitude)
        assertEquals(12, entity.validationCount)
        assertEquals(
            "http://localhost:4566/skateco-spots/spots/b2f1c9a0/photo1.webp?X-Amz-Signature=abc",
            entity.remotePhotoUrl
        )
        assertEquals(SyncStatus.SINCRONIZADO, entity.syncStatus)
    }

    @Test
    fun `uploadSpot with localPhotoPath executes createSpot, presign, S3 PUT, and confirm in order`(@TempDir tempDir: Path) = runTest {
        val webpBytes = byteArrayOf(0x52, 0x49, 0x46, 0x46, 0x10, 0x00)
        val photoFile = File(tempDir.toFile(), "spot.webp").apply { writeBytes(webpBytes) }

        val localSpot = SpotEntity(
            id = "client-uuid-1",
            name = "Spot Retiro",
            description = "Bordillos",
            obstacleCode = "LEDGE",
            obstacleLabel = "Bordillo / Cajón",
            groundState = "LISO",
            latitude = 40.4153,
            longitude = -3.6844,
            rating = 0f,
            validationCount = 0,
            localPhotoPath = photoFile.absolutePath,
            syncStatus = SyncStatus.SINCRONIZANDO,
            updatedAtEpochMs = 1_000L
        )

        val serverId = "server-uuid-99"
        coEvery { apiService.createSpot(any()) } returns SpotDto(
            id = serverId,
            nombre = "Spot Retiro",
            descripcion = "Bordillos",
            estadoSuelo = "LISO",
            estado = "PUBLICADO",
            longitud = -3.6844,
            latitud = 40.4153,
            obstaculos = listOf(ObstaculoSpotDto("o1", "LEDGE", "Bordillo / Cajón", "Bordillo / Cajón")),
            votosPositivos = 0
        )
        coEvery {
            apiService.presignPhoto(serverId, PhotoPresignRequest("image/webp", webpBytes.size.toLong()))
        } returns PhotoPresignResponse(
            uploadUrl = "http://localhost:4566/skateco-spots/spots/$serverId/img.webp?sig=1",
            objectKey = "spots/$serverId/img.webp",
            expiresInSeconds = 300
        )
        coEvery { s3DirectUploader.putWebpBytes(any(), webpBytes) } just runs
        val presignedReadUrl =
            "http://localhost:4566/skateco-spots/spots/$serverId/img.webp?X-Amz-Signature=read1"
        coEvery {
            apiService.confirmPhoto(
                serverId,
                PhotoConfirmRequest("spots/$serverId/img.webp", "image/webp", webpBytes.size.toLong())
            )
        } returns FotoSpotDto(
            id = "foto-99",
            objectKey = "spots/$serverId/img.webp",
            url = presignedReadUrl,
            formato = "image/webp",
            pesoBytes = webpBytes.size.toLong()
        )

        val result = dataSource.uploadSpot(localSpot)

        assertEquals(serverId, result.id)
        assertEquals(presignedReadUrl, result.remotePhotoUrl)
        assertEquals(photoFile.absolutePath, result.localPhotoPath)
        assertEquals(SyncStatus.SINCRONIZADO, result.syncStatus)

        coVerifyOrder {
            apiService.createSpot(
                CreateSpotRequest(
                    nombre = "Spot Retiro",
                    descripcion = "Bordillos",
                    estadoSuelo = "LISO",
                    longitud = -3.6844,
                    latitud = 40.4153,
                    obstaculos = listOf(CreateObstaculoRequest("LEDGE", "Bordillo / Cajón"))
                )
            )
            apiService.presignPhoto(serverId, PhotoPresignRequest("image/webp", webpBytes.size.toLong()))
            s3DirectUploader.putWebpBytes("http://localhost:4566/skateco-spots/spots/$serverId/img.webp?sig=1", webpBytes)
            apiService.confirmPhoto(
                serverId,
                PhotoConfirmRequest("spots/$serverId/img.webp", "image/webp", webpBytes.size.toLong())
            )
        }
    }

    @Test
    fun `uploadSpot without localPhotoPath skips presign and confirm`() = runTest {
        val localSpot = SpotEntity(
            id = "client-uuid-2",
            name = "Spot Sin Foto",
            description = "Solo texto",
            obstacleCode = "STAIRS,HANDRAIL",
            obstacleLabel = "Escaleras · Barandilla",
            groundState = "RUGOSO",
            latitude = 40.42,
            longitude = -3.70,
            rating = 0f,
            validationCount = 0,
            localPhotoPath = null,
            syncStatus = SyncStatus.SINCRONIZANDO,
            updatedAtEpochMs = 1_000L
        )
        coEvery { apiService.createSpot(any()) } returns SpotDto(
            id = "server-uuid-2",
            nombre = "Spot Sin Foto",
            descripcion = "Solo texto",
            estadoSuelo = "RUGOSO",
            longitud = -3.70,
            latitud = 40.42
        )

        val result = dataSource.uploadSpot(localSpot)

        assertEquals("server-uuid-2", result.id)
        coVerify(exactly = 1) {
            apiService.createSpot(
                CreateSpotRequest(
                    nombre = "Spot Sin Foto",
                    descripcion = "Solo texto",
                    estadoSuelo = "RUGOSO",
                    longitud = -3.70,
                    latitud = 40.42,
                    obstaculos = listOf(
                        CreateObstaculoRequest("STAIRS", "Escaleras"),
                        CreateObstaculoRequest("HANDRAIL", "Barandilla")
                    )
                )
            )
        }
        coVerify(exactly = 0) { apiService.presignPhoto(any(), any()) }
        coVerify(exactly = 0) { apiService.confirmPhoto(any(), any()) }
    }

    @Test
    fun `fetchSpotsInBounds rethrows CancellationException`() {
        every { networkMonitor.isConnected() } returns true
        coEvery { apiService.getSpotsInBounds(any(), any(), any(), any(), any()) } throws CancellationException("Cancelled")

        assertThrows(CancellationException::class.java) {
            kotlinx.coroutines.runBlocking {
                dataSource.fetchSpotsInBounds(BoundingBox(-3.75, 40.39, -3.65, 40.45))
            }
        }
    }
}
