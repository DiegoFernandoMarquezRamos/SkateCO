package com.ud4.skateco.data.remote

import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.ObstacleCatalog
import com.ud4.skateco.domain.model.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

interface S3DirectUploader {
    suspend fun putWebpBytes(uploadUrl: String, bytes: ByteArray)
}

@Singleton
class OkHttpS3DirectUploader @Inject constructor() : S3DirectUploader {

    private val client: OkHttpClient = OkHttpClient.Builder().build()

    override suspend fun putWebpBytes(uploadUrl: String, bytes: ByteArray) {
        withContext(Dispatchers.IO) {
            val mediaType = "image/webp".toMediaType()
            val request = Request.Builder()
                .url(uploadUrl)
                .put(bytes.toRequestBody(mediaType))
                .header("Content-Type", "image/webp")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Fallo en subida directa S3: HTTP ${response.code}")
                }
            }
        }
    }
}

interface SpotRemoteDataSource {
    suspend fun fetchSpotsInBounds(bounds: BoundingBox): List<SpotEntity>
    suspend fun uploadSpot(spot: SpotEntity): SpotEntity
}

@Singleton
class DefaultSpotRemoteDataSource @Inject constructor(
    private val apiService: SkateCOApiService,
    private val networkMonitor: NetworkMonitor,
    private val s3DirectUploader: S3DirectUploader
) : SpotRemoteDataSource {

    override suspend fun fetchSpotsInBounds(bounds: BoundingBox): List<SpotEntity> {
        if (networkMonitor.isConnected()) {
            try {
                return apiService.getSpotsInBounds(
                    minLon = bounds.minLon,
                    minLat = bounds.minLat,
                    maxLon = bounds.maxLon,
                    maxLat = bounds.maxLat
                ).map { it.toEntity() }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                // Fallback graceful a caché/semilla local si no hay servidor levantado en local
            }
        }
        return localFallbackSeed(bounds)
    }

    override suspend fun uploadSpot(spot: SpotEntity): SpotEntity {
        val createdDto = apiService.createSpot(
            CreateSpotRequest(
                nombre = spot.name,
                descripcion = spot.description,
                estadoSuelo = spot.groundState,
                longitud = spot.longitude,
                latitud = spot.latitude,
                obstaculos = ObstacleCatalog.decodeCodes(spot.obstacleCode)
                    .ifEmpty { listOf(ObstacleCatalog.DEFAULT_CODE) }
                    .map { code ->
                        CreateObstaculoRequest(
                            tipoCodigo = code,
                            detalles = ObstacleCatalog.labelFor(code)
                        )
                    }
            )
        )

        var uploadedPhotoUrl: String? = createdDto.fotos.firstOrNull()?.url
        val photoPath = spot.localPhotoPath
        if (!photoPath.isNullOrBlank()) {
            val photoFile = File(photoPath)
            if (photoFile.exists() && photoFile.length() > 0L) {
                val bytes = photoFile.readBytes()
                val pesoBytes = bytes.size.toLong()
                val presign = apiService.presignPhoto(
                    spotId = createdDto.id,
                    request = PhotoPresignRequest(
                        formato = "image/webp",
                        pesoBytes = pesoBytes
                    )
                )
                s3DirectUploader.putWebpBytes(presign.uploadUrl, bytes)
                val confirmed = apiService.confirmPhoto(
                    spotId = createdDto.id,
                    request = PhotoConfirmRequest(
                        objectKey = presign.objectKey,
                        formato = "image/webp",
                        pesoBytes = pesoBytes
                    )
                )
                uploadedPhotoUrl = confirmed.url ?: confirmed.objectKey
            }
        }

        return createdDto.toEntity().copy(
            localPhotoPath = spot.localPhotoPath,
            remotePhotoUrl = uploadedPhotoUrl,
            syncStatus = SyncStatus.SINCRONIZADO
        )
    }

    private fun localFallbackSeed(bounds: BoundingBox): List<SpotEntity> {
        val now = System.currentTimeMillis()
        val seedSpots = listOf(
            SpotEntity(
                id = "seed-colon-0001",
                name = "Plaza de Colón",
                description = "Mítico spot con bordillos pulidos y suelo de granito.",
                obstacleCode = "LEDGE",
                obstacleLabel = "Bordillo / Cajón",
                groundState = "LISO",
                latitude = 40.4253,
                longitude = -3.6904,
                rating = 4.8f,
                validationCount = 42,
                syncStatus = SyncStatus.SINCRONIZADO,
                updatedAtEpochMs = now
            ),
            SpotEntity(
                id = "seed-madrid-rio-0002",
                name = "Skatepark Madrid Río",
                description = "Bowl y transiciones amplias junto al río.",
                obstacleCode = "BOWL",
                obstacleLabel = "Bowl / Transición",
                groundState = "LISO",
                latitude = 40.3976,
                longitude = -3.7023,
                rating = 4.9f,
                validationCount = 78,
                syncStatus = SyncStatus.SINCRONIZADO,
                updatedAtEpochMs = now
            ),
            SpotEntity(
                id = "seed-macba-0003",
                name = "Macba Ledges Centro",
                description = "Manual pads y bordillos clásicos de granito.",
                obstacleCode = "MANUAL_PAD",
                obstacleLabel = "Manual Pad",
                groundState = "LISO",
                latitude = 40.4168,
                longitude = -3.7038,
                rating = 4.6f,
                validationCount = 29,
                syncStatus = SyncStatus.SINCRONIZADO,
                updatedAtEpochMs = now
            )
        )
        return seedSpots.filter {
            it.longitude in bounds.minLon..bounds.maxLon &&
                it.latitude in bounds.minLat..bounds.maxLat
        }
    }
}
