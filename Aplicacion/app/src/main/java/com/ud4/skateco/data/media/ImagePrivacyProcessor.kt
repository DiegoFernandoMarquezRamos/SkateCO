package com.ud4.skateco.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImagePrivacyProcessor @Inject constructor() {

    suspend fun compressToWebpAndStripExif(
        sourceFile: File,
        outputFile: File,
        maxDimensionPx: Int = 1280,
        webpQuality: Int = 82
    ): File = withContext(Dispatchers.Default) {
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOptions)

        val sampleSize = calculateInSampleSize(
            width = boundsOptions.outWidth,
            height = boundsOptions.outHeight,
            maxDimensionPx = maxDimensionPx
        )

        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = requireNotNull(BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions)) {
            "No se pudo decodificar la imagen: ${sourceFile.absolutePath}"
        }

        try {
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, webpQuality, out)
            }
        } finally {
            bitmap.recycle()
        }

        stripSensitiveExif(outputFile)
        outputFile
    }

    fun stripSensitiveExif(imageFile: File) {
        val exif = ExifInterface(imageFile.absolutePath)
        SENSITIVE_EXIF_TAGS.forEach { tag ->
            exif.setAttribute(tag, null)
        }
        exif.saveAttributes()
    }

    internal fun calculateInSampleSize(width: Int, height: Int, maxDimensionPx: Int): Int {
        var inSampleSize = 1
        if (width > maxDimensionPx || height > maxDimensionPx) {
            val halfWidth = width / 2
            val halfHeight = height / 2
            while ((halfWidth / inSampleSize) >= maxDimensionPx &&
                (halfHeight / inSampleSize) >= maxDimensionPx
            ) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    companion object {
        val SENSITIVE_EXIF_TAGS = listOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL
        )
    }
}
