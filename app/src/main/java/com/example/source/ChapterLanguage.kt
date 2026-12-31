package com.example.source

/** Chapter language comes from source metadata, never from the display title. */
object ChapterLanguage {
    val ALL_SUPPORTED: List<String> = listOf("pt-br", "es", "en", "it")

    fun normalize(code: String): String = code.trim().lowercase(java.util.Locale.ROOT).replace('_', '-')

    fun isPortuguese(code: String): Boolean = normalize(code) in setOf("pt-br", "pt")

    fun requested(code: String): Set<String>? = when (val value = normalize(code)) {
        "all" -> null
        "" -> setOf("pt-br", "pt")
        "pt-br" -> setOf("pt-br", "pt")
        "pt-pt" -> setOf("pt")
        "es", "es-la", "es-es" -> setOf("es", "es-la", "es-es")
        else -> setOf(value)
    }

    fun matches(actual: String, selected: String): Boolean =
        requested(selected)?.contains(normalize(actual)) ?: true

    fun sanitizeEnabled(codes: Set<String>): Set<String> {
        val valid = ALL_SUPPORTED.toSet()
        val normalized = codes.mapNotNull { raw ->
            val norm = normalize(raw)
            when {
                norm in valid -> norm
                norm == "pt" -> "pt-br"
                norm in setOf("es-la", "es-es") -> "es"
                else -> null
            }
        }.toSet()
        return normalized.ifEmpty { setOf("pt-br") }
    }
}
