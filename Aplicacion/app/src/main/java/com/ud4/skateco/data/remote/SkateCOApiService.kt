package com.ud4.skateco.data.remote

import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.domain.model.SyncStatus
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

@Serializable
data class LoginRequest(
    val email: String,
    val password: String
)

@Serializable
data class RegisterRequest(
    val username: String,
    val email: String,
    val password: String
)

@Serializable
data class AuthResponse(
    val token: String,
    val role: String,
    val email: String? = null
)

@Serializable
data class SpotDto(
    val id: String,
    val name: String,
    val description: String = "",
    val obstacleCode: String = "LEDGE",
    val obstacleLabel: String = "Bordillo / Cajón",
    val groundState: String = "LISO",
    val latitude: Double,
    val longitude: Double,
    val rating: Float = 0f,
    val validationCount: Int = 0,
    val remotePhotoUrl: String? = null
) {
    fun toEntity(now: Long = System.currentTimeMillis()): SpotEntity = SpotEntity(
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
        localPhotoPath = null,
        remotePhotoUrl = remotePhotoUrl,
        syncStatus = SyncStatus.SINCRONIZADO,
        updatedAtEpochMs = now
    )
}

@Serializable
data class CreateSpotRequest(
    val id: String,
    val name: String,
    val description: String,
    val groundState: String,
    val obstacleCode: String,
    val latitude: Double,
    val longitude: Double
)

interface SkateCOApiService {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("api/auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    @GET("api/spots")
    suspend fun getSpotsInBounds(
        @Query("minLon") minLon: Double,
        @Query("minLat") minLat: Double,
        @Query("maxLon") maxLon: Double,
        @Query("maxLat") maxLat: Double
    ): List<SpotDto>

    @POST("api/spots")
    suspend fun createSpot(@Body request: CreateSpotRequest): SpotDto
}
