package com.ud4.skateco.data.media

import androidx.exifinterface.media.ExifInterface
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class ImagePrivacyProcessorTest {

    @Test
    fun `calculateInSampleSize subsamples oversized images to power of two`() {
        val processor = ImagePrivacyProcessor()
        val sampleSize = processor.calculateInSampleSize(
            width = 4032,
            height = 3024,
            maxDimensionPx = 1280
        )
        assertEquals(2, sampleSize)
    }

    @Test
    fun `compressToWebpAndStripExif subsamples, compresses to WebP, and strips GPS MAKE MODEL EXIF tags`(@TempDir tempDir: Path) = runTest {
        val sourceFile = File(tempDir.toFile(), "spot_raw.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val outputFile = File(tempDir.toFile(), "spot_clean.webp")

        val bitmapProcessor = mockk<BitmapProcessor>()
        val exifTagEditor = mockk<ExifTagEditor>()

        every { bitmapProcessor.decodeBounds(sourceFile.absolutePath) } returns (4032 to 3024)
        every {
            bitmapProcessor.decodeAndCompressWebp(
                sourcePath = sourceFile.absolutePath,
                sampleSize = 2,
                outputFile = outputFile,
                webpQuality = 82
            )
        } answers {
            outputFile.writeBytes(byteArrayOf(0x52, 0x49, 0x46, 0x46)) // RIFF WebP header
        }
        every { exifTagEditor.stripTags(outputFile, any()) } just runs

        val processor = ImagePrivacyProcessor(bitmapProcessor, exifTagEditor)
        val result = processor.compressToWebpAndStripExif(sourceFile, outputFile)

        assertEquals(outputFile, result)
        assertTrue(outputFile.exists())

        verify(exactly = 1) {
            bitmapProcessor.decodeAndCompressWebp(
                sourcePath = sourceFile.absolutePath,
                sampleSize = 2,
                outputFile = outputFile,
                webpQuality = 82
            )
        }
        verify(exactly = 1) {
            exifTagEditor.stripTags(
                outputFile,
                match { tags ->
                    tags.contains(ExifInterface.TAG_GPS_LATITUDE) &&
                        tags.contains(ExifInterface.TAG_GPS_LONGITUDE) &&
                        tags.contains(ExifInterface.TAG_MAKE) &&
                        tags.contains(ExifInterface.TAG_MODEL)
                }
            )
        }
    }
}
