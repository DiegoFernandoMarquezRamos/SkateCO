package com.ud4.skateco.data.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

sealed interface LocationResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val accuracyMeters: Float? = null
    ) : LocationResult

    data object PermissionDenied : LocationResult
    data object ProviderDisabled : LocationResult
    data object MockLocationRejected : LocationResult
    data object Unavailable : LocationResult
}

fun LocationResult.toUserMessage(): String? = when (this) {
    is LocationResult.Success -> null
    LocationResult.PermissionDenied ->
        "Necesitamos permiso de ubicación para fijar las coordenadas del spot."
    LocationResult.ProviderDisabled ->
        "El GPS está desactivado. Actívalo en los ajustes del dispositivo."
    LocationResult.MockLocationRejected ->
        "Ubicación simulada detectada. Desactiva las ubicaciones falsas para continuar."
    LocationResult.Unavailable ->
        "No se pudo obtener tu ubicación. Inténtalo de nuevo al aire libre."
}

interface LocationProvider {
    /** Lectura puntual de la ubicación real del dispositivo; rechaza ubicaciones simuladas. */
    suspend fun getCurrentLocation(): LocationResult
}

/**
 * Implementación nativa con [LocationManager] (sin Play Services).
 * minSdk 31: `Location.isMock` está disponible siempre.
 */
@Singleton
class AndroidLocationProvider @Inject constructor(
    @ApplicationContext private val context: Context
) : LocationProvider {

    override suspend fun getCurrentLocation(): LocationResult {
        if (!hasLocationPermission()) return LocationResult.PermissionDenied

        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return LocationResult.Unavailable

        val enabledProviders = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { provider -> isProviderEnabledSafe(manager, provider) }
        if (enabledProviders.isEmpty()) return LocationResult.ProviderDisabled

        for (provider in enabledProviders) {
            val fresh = withTimeoutOrNull(FIX_TIMEOUT_MS) { requestSingleFix(manager, provider) }
            if (fresh != null) return classify(fresh)
        }

        val lastKnown = enabledProviders.firstNotNullOfOrNull { lastKnownSafe(manager, it) }
        return if (lastKnown != null) classify(lastKnown) else LocationResult.Unavailable
    }

    private fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun isProviderEnabledSafe(manager: LocationManager, provider: String): Boolean =
        try {
            manager.isProviderEnabled(provider)
        } catch (_: IllegalArgumentException) {
            false
        }

    private fun lastKnownSafe(manager: LocationManager, provider: String): Location? =
        try {
            manager.getLastKnownLocation(provider)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private suspend fun requestSingleFix(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                manager.getCurrentLocation(
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(context)
                ) { location ->
                    if (continuation.isActive) continuation.resume(location)
                }
            } catch (_: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            } catch (_: IllegalArgumentException) {
                if (continuation.isActive) continuation.resume(null)
            }
        }

    private fun classify(location: Location): LocationResult =
        if (location.isMock) {
            LocationResult.MockLocationRejected
        } else {
            LocationResult.Success(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = if (location.hasAccuracy()) location.accuracy else null
            )
        }

    private companion object {
        const val FIX_TIMEOUT_MS = 8_000L
    }
}
