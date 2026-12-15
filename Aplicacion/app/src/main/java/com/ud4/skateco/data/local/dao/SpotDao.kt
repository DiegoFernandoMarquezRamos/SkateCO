package com.ud4.skateco.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.domain.model.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface SpotDao {

    @Query(
        """
        SELECT * FROM spots
        WHERE (:obstacleCode = 'ALL' OR (',' || obstacleCode || ',') LIKE '%,' || :obstacleCode || ',%')
          AND (:query = '' OR name LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%')
        ORDER BY updatedAtEpochMs DESC
        """
    )
    fun observeSpots(query: String = "", obstacleCode: String = "ALL"): Flow<List<SpotEntity>>

    @Query("SELECT * FROM spots WHERE id = :id")
    suspend fun getById(id: String): SpotEntity?

    @Query("SELECT * FROM spots WHERE id = :id")
    fun observeById(id: String): Flow<SpotEntity?>

    @Query("SELECT * FROM spots WHERE syncStatus IN ('PENDIENTE_SYNC', 'ERROR_SYNC') ORDER BY updatedAtEpochMs ASC")
    suspend fun getPendingForSync(): List<SpotEntity>

    @Query("SELECT id FROM spots WHERE syncStatus IN ('PENDIENTE_SYNC', 'SINCRONIZANDO')")
    suspend fun getProtectedLocalIds(): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(spot: SpotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(spots: List<SpotEntity>)

    @Query("UPDATE spots SET syncStatus = :status, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: SyncStatus, updatedAtEpochMs: Long)

    /**
     * Refresca spots desde el servidor sin sobrescribir nunca registros locales
     * que estén en PENDIENTE_SYNC o SINCRONIZANDO.
     */
    suspend fun mergeRemoteSpotsPreservingPending(remoteSpots: List<SpotEntity>) {
        val protectedIds = getProtectedLocalIds().toSet()
        val safeToUpsert = remoteSpots.filter { it.id !in protectedIds }
        if (safeToUpsert.isNotEmpty()) {
            upsertAll(safeToUpsert)
        }
    }
}
