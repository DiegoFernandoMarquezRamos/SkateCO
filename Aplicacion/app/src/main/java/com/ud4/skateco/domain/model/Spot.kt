package com.ud4.skateco.domain.model

data class BoundingBox(
    val minLon: Double,
    val minLat: Double,
    val maxLon: Double,
    val maxLat: Double
)

data class Spot(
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
    val syncStatus: SyncStatus = SyncStatus.SINCRONIZADO,
    val updatedAtEpochMs: Long = 0L
)
