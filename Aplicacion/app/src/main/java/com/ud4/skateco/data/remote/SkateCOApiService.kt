package com.ud4.skateco.data.remote

import com.ud4.skateco.data.local.entity.SpotEntity
import com.ud4.skateco.domain.model.ObstacleCatalog
import com.ud4.skateco.domain.model.SyncStatus
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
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
data class AuthUserDto(
    val id: String,
    val username: String,
    val email: String,
    val rol: String
)

@Serializable
data class AuthResponse(
    val token: String,
    val tokenType: String = "Bearer",
    val expiresInMs: Long = 86_400_000L,
    val user: AuthUserDto
)

@Serializable
data class ObstaculoSpotDto(
    val id: String,
    val codigo: String,
    val nombreEs: String,
    val detalles: String? = null
)

@Serializable
data class FotoSpotDto(
    val id: String,
    val objectKey: String,
    val url: String? = null,
    val formato: String,
    val pesoBytes: Long
)

@Serializable
data class SpotDto(
    val id: String,
    val nombre: String,
    val descripcion: String = "",
    val estadoSuelo: String = "LISO",
    val estado: String = "PUBLICADO",
    val longitud: Double,
    val latitud: Double,
    val fechaCreacion: String? = null,
    val obstaculos: List<ObstaculoSpotDto> = emptyList(),
    val fotos: List<FotoSpotDto> = emptyList(),
    val votosPositivos: Int = 0
) {
    fun toEntity(now: Long = System.currentTimeMillis()): SpotEntity {
        return SpotEntity(
            id = id,
            name = nombre,
            description = descripcion,
            obstacleCode = if (obstaculos.isEmpty()) {
                ObstacleCatalog.DEFAULT_CODE
            } else {
                obstaculos.joinToString(ObstacleCatalog.SEPARATOR) { it.codigo }
            },
            obstacleLabel = if (obstaculos.isEmpty()) {
                ObstacleCatalog.labelFor(ObstacleCatalog.DEFAULT_CODE)
            } else {
                obstaculos.joinToString(ObstacleCatalog.LABEL_SEPARATOR) { it.nombreEs }
            },
            groundState = estadoSuelo,
            latitude = latitud,
            longitude = longitud,
            rating = if (votosPositivos > 0) 5.0f else 0f,
            validationCount = votosPositivos,
            localPhotoPath = null,
            remotePhotoUrl = fotos.firstOrNull()?.url,
            syncStatus = SyncStatus.SINCRONIZADO,
            updatedAtEpochMs = now
        )
    }
}

@Serializable
data class CreateObstaculoRequest(
    val tipoCodigo: String,
    val detalles: String? = null
)

@Serializable
data class CreateSpotRequest(
    val nombre: String,
    val descripcion: String,
    val estadoSuelo: String,
    val longitud: Double,
    val latitud: Double,
    val obstaculos: List<CreateObstaculoRequest> = emptyList()
)

@Serializable
data class PhotoPresignRequest(
    val formato: String = "image/webp",
    val pesoBytes: Long
)

@Serializable
data class PhotoPresignResponse(
    val uploadUrl: String,
    val objectKey: String,
    val expiresInSeconds: Long
)

@Serializable
data class PhotoConfirmRequest(
    val objectKey: String,
    val formato: String = "image/webp",
    val pesoBytes: Long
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
        @Query("maxLat") maxLat: Double,
        @Query("obstaculos") obstaculos: List<String>? = null
    ): List<SpotDto>

    @POST("api/spots")
    suspend fun createSpot(@Body request: CreateSpotRequest): SpotDto

    @POST("api/spots/{spotId}/photos/presign")
    suspend fun presignPhoto(
        @Path("spotId") spotId: String,
        @Body request: PhotoPresignRequest
    ): PhotoPresignResponse

    @POST("api/spots/{spotId}/photos/confirm")
    suspend fun confirmPhoto(
        @Path("spotId") spotId: String,
        @Body request: PhotoConfirmRequest
    ): FotoSpotDto
}
