package com.ud4.skateco.data.media

import org.tensorflow.lite.Interpreter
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
}
