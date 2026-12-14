package com.ud4.skateco.data.media

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EdgeAiSpotFilterTest {

    @Test
    fun `createInterpreterOptions enables XNNPACK and disables NNAPI`() {
        val filter = EdgeAiSpotFilter()
        val options = filter.createInterpreterOptions(EdgeAiDelegate.XNNPACK, numThreads = 2)

        assertTrue(options.useXNNPACK ?: false)
        assertFalse(options.useNNAPI ?: true)
    }

    @Test
    fun `createInterpreterOptions for GPU also keeps NNAPI disabled`() {
        val filter = EdgeAiSpotFilter()
        val options = filter.createInterpreterOptions(EdgeAiDelegate.GPU, numThreads = 2)

        assertFalse(options.useNNAPI ?: true)
    }
}
