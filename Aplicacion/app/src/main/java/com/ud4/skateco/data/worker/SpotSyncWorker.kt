package com.ud4.skateco.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.ud4.skateco.data.local.dao.SpotDao
import com.ud4.skateco.data.remote.SpotRemoteDataSource
import com.ud4.skateco.domain.model.SyncStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class SpotSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val spotDao: SpotDao,
    private val remoteDataSource: SpotRemoteDataSource
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val pendingSpots = spotDao.getPendingForSync()
        if (pendingSpots.isEmpty()) {
            return Result.success()
        }

        var hasFailure = false
        for (spot in pendingSpots) {
            spotDao.updateSyncStatus(
                id = spot.id,
                status = SyncStatus.SINCRONIZANDO,
                updatedAtEpochMs = System.currentTimeMillis()
            )
            try {
                val synced = remoteDataSource.uploadSpot(spot)
                spotDao.upsert(
                    synced.copy(
                        syncStatus = SyncStatus.SINCRONIZADO,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                spotDao.updateSyncStatus(
                    id = spot.id,
                    status = SyncStatus.ERROR_SYNC,
                    updatedAtEpochMs = System.currentTimeMillis()
                )
                hasFailure = true
            }
        }

        return if (hasFailure) Result.retry() else Result.success()
    }

    companion object {
        const val UNIQUE_WORK_NAME = "spot_sync_work"
    }
}
