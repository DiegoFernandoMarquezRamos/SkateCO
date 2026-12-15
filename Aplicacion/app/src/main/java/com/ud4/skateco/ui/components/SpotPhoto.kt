package com.ud4.skateco.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.ud4.skateco.ui.theme.AsphaltDark
import com.ud4.skateco.ui.theme.ConcreteSurfaceVariant
import java.io.File

internal sealed interface SpotPhotoSource {
    data class LocalFile(val file: File) : SpotPhotoSource
    data class RemoteUrl(val url: String, val cacheKey: String) : SpotPhotoSource
    data object None : SpotPhotoSource
}

internal fun stablePhotoCacheKey(remoteUrl: String): String =
    remoteUrl.substringBefore("?")

internal fun resolveSpotPhotoSource(
    localPhotoPath: String?,
    remotePhotoUrl: String?
): SpotPhotoSource {
    if (!localPhotoPath.isNullOrBlank()) {
        val file = File(localPhotoPath)
        if (file.exists() && file.length() > 0L) {
            return SpotPhotoSource.LocalFile(file)
        }
    }
    if (!remotePhotoUrl.isNullOrBlank() &&
        (remotePhotoUrl.startsWith("http://") || remotePhotoUrl.startsWith("https://"))
    ) {
        return SpotPhotoSource.RemoteUrl(
            url = remotePhotoUrl,
            cacheKey = stablePhotoCacheKey(remotePhotoUrl)
        )
    }
    return SpotPhotoSource.None
}

/**
 * Renderiza la foto de un spot con prioridad offline-first:
 * 1) Archivo local WebP en disco (creación offline inmediata)
 * 2) URL prefirmada remota vía Coil 3 con diskCacheKey/memoryCacheKey estable (sin query params)
 * 3) Placeholder urbano por defecto
 */
@Composable
fun SpotPhoto(
    localPhotoPath: String?,
    remotePhotoUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    showVerticalScrim: Boolean = false,
    placeholder: @Composable () -> Unit
) {
    val context = LocalContext.current
    val source = remember(localPhotoPath, remotePhotoUrl) {
        resolveSpotPhotoSource(localPhotoPath, remotePhotoUrl)
    }

    Box(
        modifier = modifier.background(
            brush = Brush.verticalGradient(
                colors = listOf(ConcreteSurfaceVariant, AsphaltDark)
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        when (source) {
            SpotPhotoSource.None -> placeholder()

            is SpotPhotoSource.LocalFile -> {
                val request = remember(source.file.absolutePath) {
                    ImageRequest.Builder(context)
                        .data(source.file)
                        .crossfade(true)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                    loading = { placeholder() },
                    error = { placeholder() }
                )
                if (showVerticalScrim) {
                    SpotPhotoVerticalScrim()
                }
            }

            is SpotPhotoSource.RemoteUrl -> {
                val request = remember(source.url, source.cacheKey) {
                    ImageRequest.Builder(context)
                        .data(source.url)
                        .diskCacheKey(source.cacheKey)
                        .memoryCacheKey(source.cacheKey)
                        .crossfade(true)
                        .build()
                }
                SubcomposeAsyncImage(
                    model = request,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = Modifier.fillMaxSize(),
                    loading = { placeholder() },
                    error = { placeholder() }
                )
                if (showVerticalScrim) {
                    SpotPhotoVerticalScrim()
                }
            }
        }
    }
}

@Composable
private fun SpotPhotoVerticalScrim() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    0.0f to Color.Black.copy(alpha = 0.45f),
                    0.35f to Color.Transparent,
                    0.65f to Color.Transparent,
                    1.0f to Color.Black.copy(alpha = 0.60f)
                )
            )
    )
}
