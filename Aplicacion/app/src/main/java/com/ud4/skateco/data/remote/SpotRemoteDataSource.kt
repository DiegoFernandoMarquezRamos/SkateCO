package com.ud4.skateco.data.remote

import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.SyncStatus
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

interface SpotRemoteDataSource {
    suspend fun fetchSpotsInBounds(bounds: BoundingBox): List<SpotEntity>
    suspend fun uploadSpot(spot: SpotEntity): SpotEntity
}

@Singleton
class DefaultSpotRemoteDataSource @Inject constructor(
    private val apiService: SkateCOApiService,
    private val networkMonitor: NetworkMonitor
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
        val dto = apiService.createSpot(
            CreateSpotRequest(
                id = spot.id,
                name = spot.name,
                description = spot.description,
                groundState = spot.groundState,
                obstacleCode = spot.obstacleCode,
                latitude = spot.latitude,
                longitude = spot.longitude
            )
        )
        return dto.toEntity().copy(
            localPhotoPath = spot.localPhotoPath,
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
