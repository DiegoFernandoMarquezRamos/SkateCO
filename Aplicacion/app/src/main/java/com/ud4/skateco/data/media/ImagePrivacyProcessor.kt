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

fun interface ExifTagEditor {
    fun stripTags(imageFile: File, tags: List<String>)
}

class AndroidExifTagEditor : ExifTagEditor {
    override fun stripTags(imageFile: File, tags: List<String>) {
        val exif = ExifInterface(imageFile.absolutePath)
        tags.forEach { tag ->
            exif.setAttribute(tag, null)
        }
        exif.saveAttributes()
    }
}

interface BitmapProcessor {
    fun decodeBounds(path: String): Pair<Int, Int>
    fun decodeAndCompressWebp(
        sourcePath: String,
        sampleSize: Int,
        outputFile: File,
        webpQuality: Int
    )
}

class AndroidBitmapProcessor : BitmapProcessor {
    override fun decodeBounds(path: String): Pair<Int, Int> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        return options.outWidth to options.outHeight
    }

    override fun decodeAndCompressWebp(
        sourcePath: String,
        sampleSize: Int,
        outputFile: File,
        webpQuality: Int
    ) {
        val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val bitmap = requireNotNull(BitmapFactory.decodeFile(sourcePath, decodeOptions)) {
            "No se pudo decodificar la imagen: $sourcePath"
        }
        try {
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.WEBP_LOSSY, webpQuality, out)
            }
        } finally {
            bitmap.recycle()
        }
    }
}

@Singleton
class ImagePrivacyProcessor(
    private val bitmapProcessor: BitmapProcessor,
    private val exifTagEditor: ExifTagEditor
) {
    @Inject
    constructor() : this(
        bitmapProcessor = AndroidBitmapProcessor(),
        exifTagEditor = AndroidExifTagEditor()
    )

    suspend fun compressToWebpAndStripExif(
        sourceFile: File,
        outputFile: File,
        maxDimensionPx: Int = 1280,
        webpQuality: Int = 82
    ): File = withContext(Dispatchers.Default) {
        val (outWidth, outHeight) = bitmapProcessor.decodeBounds(sourceFile.absolutePath)
        val sampleSize = calculateInSampleSize(
            width = outWidth,
            height = outHeight,
            maxDimensionPx = maxDimensionPx
        )
        bitmapProcessor.decodeAndCompressWebp(
            sourcePath = sourceFile.absolutePath,
            sampleSize = sampleSize,
            outputFile = outputFile,
            webpQuality = webpQuality
        )
        stripSensitiveExif(outputFile)
        outputFile
    }

    fun stripSensitiveExif(imageFile: File) {
        exifTagEditor.stripTags(imageFile, SENSITIVE_EXIF_TAGS)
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
