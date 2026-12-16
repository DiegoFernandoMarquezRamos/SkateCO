package com.ud4.skateco.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.Interpreter
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

enum class EdgeAiDelegate {
    XNNPACK,
    GPU
}

@Singleton
class EdgeAiSpotFilter @Inject constructor() {

    /**
     * Construye opciones de LiteRT usando exclusivamente XNNPACK o GPU.
     * Nunca habilita NNAPI según las reglas de arquitectura SCO.
     */
    fun createInterpreterOptions(
        delegate: EdgeAiDelegate = EdgeAiDelegate.XNNPACK,
        numThreads: Int = 2
    ): Interpreter.Options {
        return Interpreter.Options().apply {
            setUseNNAPI(false)
            setNumThreads(numThreads)
            when (delegate) {
                EdgeAiDelegate.XNNPACK -> setUseXNNPACK(true)
                EdgeAiDelegate.GPU -> setUseXNNPACK(false)
            }
        }
    }

    /**
     * Pre-filtro local (RF-10) previo a la inferencia LiteRT: descarta imágenes ilegibles
     * o prácticamente negras sin bloquear el hilo principal (`Dispatchers.Default`).
     */
    suspend fun isAcceptableImage(imageFile: File): Boolean = withContext(Dispatchers.Default) {
        if (!imageFile.exists() || imageFile.length() == 0L) return@withContext false

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(imageFile.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext false

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > SAMPLE_MAX_SIDE_PX ||
            bounds.outHeight / sampleSize > SAMPLE_MAX_SIDE_PX
        ) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, options)
            ?: return@withContext false

        try {
            meanLuminance(bitmap) >= MIN_MEAN_LUMINANCE
        } finally {
            bitmap.recycle()
        }
    }

    private fun meanLuminance(bitmap: Bitmap): Double {
        val width = bitmap.width
        val height = bitmap.height
        if (width == 0 || height == 0) return 0.0
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        var sum = 0.0
        for (pixel in pixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            sum += 0.299 * r + 0.587 * g + 0.114 * b
        }
        return sum / pixels.size
    }

    private companion object {
        const val SAMPLE_MAX_SIDE_PX = 128
        const val MIN_MEAN_LUMINANCE = 12.0
    }
}
