package com.rocioplata.familyfinaiapp.domain.proposals

import java.text.Normalizer
import java.util.Locale

/**
 * Forma de comparar conceptos de movimientos en las propuestas (019): sin distinguir mayúsculas, tildes ni espacios
 * sobrantes. No agrupa conceptos parecidos («Uber» y «Uber Trip» son distintos).
 */
object ConceptKey {
    private val WHITESPACE = Regex("\\s+")
    private val COMBINING_MARKS = Regex("\\p{Mn}+")

    fun of(title: String): String {
        val collapsed = title.trim().replace(WHITESPACE, " ")
        return Normalizer.normalize(collapsed, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .lowercase(Locale.ROOT)
    }
}
