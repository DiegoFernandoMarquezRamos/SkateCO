package com.ud4.skateco.data.repository

import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.ud4.skateco.data.local.dao.SpotDao
import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.data.remote.SpotRemoteDataSource
import com.ud4.skateco.data.worker.SpotSyncWorker
import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.model.SyncStatus
import com.ud4.skateco.domain.repository.SpotRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpotRepositoryImpl @Inject constructor(
    private val spotDao: SpotDao,
    private val remoteDataSource: SpotRemoteDataSource,
    private val workManager: WorkManager
) : SpotRepository {

    override fun observeSpots(query: String, obstacleCode: String): Flow<List<Spot>> =
        spotDao.observeSpots(query = query.trim(), obstacleCode = obstacleCode)
            .map { entities -> entities.map { it.toDomain() } }

    override fun observeSpotById(id: String): Flow<Spot?> =
        spotDao.observeById(id).map { it?.toDomain() }

    override suspend fun refreshSpotsInBounds(bounds: BoundingBox): Result<Unit> {
        return try {
            val remoteSpots = remoteDataSource.fetchSpotsInBounds(bounds)
            spotDao.mergeRemoteSpotsPreservingPending(remoteSpots)
            Result.success(Unit)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun createSpotOffline(
        name: String,
        description: String,
        groundState: String,
        obstacleCode: String,
        obstacleLabel: String,
        latitude: Double,
        longitude: Double,
        localPhotoPath: String?
    ): Spot {
        val now = System.currentTimeMillis()
        val clientId = UUID.randomUUID().toString()
        val entity = SpotEntity(
            id = clientId,
            name = name,
            description = description,
            obstacleCode = obstacleCode,
            obstacleLabel = obstacleLabel,
            groundState = groundState,
            latitude = latitude,
            longitude = longitude,
            rating = 0f,
            validationCount = 0,
            localPhotoPath = localPhotoPath,
            remotePhotoUrl = null,
            syncStatus = SyncStatus.PENDIENTE_SYNC,
            updatedAtEpochMs = now
        )
        spotDao.upsert(entity)
        enqueueSyncWork()
        return entity.toDomain()
    }

    override suspend fun syncPendingSpots(): Result<Int> {
        return try {
            val pending = spotDao.getPendingForSync()
            var syncedCount = 0
            for (spot in pending) {
                spotDao.updateSyncStatus(spot.id, SyncStatus.SINCRONIZANDO, System.currentTimeMillis())
                try {
                    val uploaded = remoteDataSource.uploadSpot(spot)
                    spotDao.upsert(uploaded.copy(syncStatus = SyncStatus.SINCRONIZADO))
                    syncedCount++
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    spotDao.updateSyncStatus(spot.id, SyncStatus.ERROR_SYNC, System.currentTimeMillis())
                }
            }
            Result.success(syncedCount)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun enqueueSyncWork() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = OneTimeWorkRequestBuilder<SpotSyncWorker>()
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniqueWork(
            SpotSyncWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }
}
