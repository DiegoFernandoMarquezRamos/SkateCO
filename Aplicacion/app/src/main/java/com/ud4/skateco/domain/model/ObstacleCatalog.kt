package com.ud4.skateco.domain.model

/**
 * Catálogo local de tipos de obstáculo (espejo de `tipos_obstaculo`) y utilidades para
 * codificar varios obstáculos en la columna `obstacleCode` de Room sin migración de esquema.
 *
 * Formato: códigos separados por coma (`"LEDGE,STAIRS"`). El filtro del DAO usa
 * `(',' || obstacleCode || ',') LIKE '%,CODE,%'`.
 */
object ObstacleCatalog {
    private val labels = linkedMapOf(
        "LEDGE" to "Bordillo / Cajón",
        "STAIRS" to "Escaleras",
        "HANDRAIL" to "Barandilla",
        "MANUAL_PAD" to "Manual Pad",
        "BANK" to "Plano Inclinado",
        "GAP" to "Gap / Salto",
        "BOWL" to "Bowl / Transición"
    )

    const val SEPARATOR = ","
    const val LABEL_SEPARATOR = " · "
    const val DEFAULT_CODE = "LEDGE"

    fun labelFor(code: String): String = labels[code] ?: code

    fun encodeCodes(codes: Collection<String>): String =
        codes.ifEmpty { listOf(DEFAULT_CODE) }.joinToString(SEPARATOR)

    fun encodeLabels(codes: Collection<String>): String =
        codes.ifEmpty { listOf(DEFAULT_CODE) }.joinToString(LABEL_SEPARATOR) { labelFor(it) }

    fun decodeCodes(raw: String): List<String> =
        raw.split(SEPARATOR).map { it.trim() }.filter { it.isNotEmpty() }
}
