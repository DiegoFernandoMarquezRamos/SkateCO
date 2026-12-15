package com.ud4.skateco.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.nio.file.Path

class SpotPhotoResolverTest {

    @Test
    fun `resolveSpotPhotoSource prioritizes existing local WebP file over remote URL`(@TempDir tempDir: Path) {
        val localFile = File(tempDir.toFile(), "local.webp").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val remoteUrl = "http://localhost:4566/skateco-spots/spots/1/img.webp?X-Amz-Signature=xyz"

        val source = resolveSpotPhotoSource(
            localPhotoPath = localFile.absolutePath,
            remotePhotoUrl = remoteUrl
        )

        assertTrue(source is SpotPhotoSource.LocalFile)
        assertEquals(localFile.absolutePath, (source as SpotPhotoSource.LocalFile).file.absolutePath)
    }

    @Test
    fun `resolveSpotPhotoSource uses remote http URL with query-stripped stable cache key`() {
        val remoteUrl = "http://localhost:4566/skateco-spots/spots/1/img.webp?X-Amz-Signature=sig1&X-Amz-Expires=3600"

        val source = resolveSpotPhotoSource(
            localPhotoPath = null,
            remotePhotoUrl = remoteUrl
        )

        assertTrue(source is SpotPhotoSource.RemoteUrl)
        val remote = source as SpotPhotoSource.RemoteUrl
        assertEquals(remoteUrl, remote.url)
        assertEquals("http://localhost:4566/skateco-spots/spots/1/img.webp", remote.cacheKey)
    }

    @Test
    fun `resolveSpotPhotoSource returns None for raw objectKey without http scheme`() {
        val source = resolveSpotPhotoSource(
            localPhotoPath = "/non/existent/file.webp",
            remotePhotoUrl = "spots/1/img.webp"
        )

        assertEquals(SpotPhotoSource.None, source)
    }
}
