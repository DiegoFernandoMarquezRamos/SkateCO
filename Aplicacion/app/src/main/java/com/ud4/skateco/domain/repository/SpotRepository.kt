package com.ud4.skateco.domain.repository

import com.ud4.skateco.domain.model.BoundingBox
import com.ud4.skateco.domain.model.Spot
import kotlinx.coroutines.flow.Flow

interface SpotRepository {
    fun observeSpots(query: String = "", obstacleCode: String = "ALL"): Flow<List<Spot>>

    fun observeSpotById(id: String): Flow<Spot?>

    suspend fun refreshSpotsInBounds(bounds: BoundingBox): Result<Unit>

    suspend fun createSpotOffline(
        name: String,
        description: String,
        groundState: String,
        obstacleCode: String,
        obstacleLabel: String,
        latitude: Double,
        longitude: Double,
        localPhotoPath: String? = null
    ): Spot

    suspend fun syncPendingSpots(): Result<Int>
}
