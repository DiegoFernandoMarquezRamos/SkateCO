package com.ud4.skateco.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.ud4.skateco.domain.model.Spot
import com.ud4.skateco.domain.model.SyncStatus

@Entity(tableName = "spots")
data class SpotEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    val description: String,
    val obstacleCode: String,
    val obstacleLabel: String,
    val groundState: String,
    val latitude: Double,
    val longitude: Double,
    val rating: Float,
    val validationCount: Int,
    val localPhotoPath: String? = null,
    val remotePhotoUrl: String? = null,
    val syncStatus: SyncStatus,
    val updatedAtEpochMs: Long
) {
    fun toDomain(): Spot = Spot(
        id = id,
        name = name,
        description = description,
        obstacleCode = obstacleCode,
        obstacleLabel = obstacleLabel,
        groundState = groundState,
        latitude = latitude,
        longitude = longitude,
        rating = rating,
        validationCount = validationCount,
        localPhotoPath = localPhotoPath,
        remotePhotoUrl = remotePhotoUrl,
        syncStatus = syncStatus,
        updatedAtEpochMs = updatedAtEpochMs
    )

    companion object {
        fun fromDomain(spot: Spot): SpotEntity = SpotEntity(
            id = spot.id,
            name = spot.name,
            description = spot.description,
            obstacleCode = spot.obstacleCode,
            obstacleLabel = spot.obstacleLabel,
            groundState = spot.groundState,
            latitude = spot.latitude,
            longitude = spot.longitude,
            rating = spot.rating,
            validationCount = spot.validationCount,
            localPhotoPath = spot.localPhotoPath,
            remotePhotoUrl = spot.remotePhotoUrl,
            syncStatus = spot.syncStatus,
            updatedAtEpochMs = spot.updatedAtEpochMs
        )
    }
}
