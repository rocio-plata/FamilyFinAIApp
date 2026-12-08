package com.rocioplata.familyfinaiapp.domain.ai

import java.time.Instant
import java.time.LocalDate

/** Reglas puras del texto y de la revisión de una sugerencia (RF-02, RF-04 a RF-06, RF-09, CA-19). */
object AiReview {
    /** Tope del backend para `rawText`, contado en caracteres UTF-16 como el backend. */
    const val MAX_TEXT_LENGTH = 500

    /** Por debajo de esta confianza la revisión avisa de que conviene revisar bien (RF-06). */
    const val LOW_CONFIDENCE = 0.7

    /** El texto se puede enviar si, recortado, tiene de 1 a [MAX_TEXT_LENGTH] caracteres (RF-02). */
    fun isValidText(text: String): Boolean = text.trim().length in 1..MAX_TEXT_LENGTH

    /**
     * Añade lo dictado al final de [current], separado por un espacio si hace falta (RF-03). Nunca recorta por el tope de
     * [MAX_TEXT_LENGTH]: si lo pasa, el campo lo marca y la persona recorta a mano (RF-04).
     */
    fun appendDictation(current: String, dictated: String): String {
        val addition = dictated.trim()
        return when {
            addition.isEmpty() -> current
            current.isEmpty() || current.last().isWhitespace() -> current + addition
            else -> "$current $addition"
        }
    }

    fun isLowConfidence(suggestion: AiSuggestion): Boolean = suggestion.confidence < LOW_CONFIDENCE

    /** El monto propuesto no está en la moneda actual de la familia: el campo se deja vacío (CA-19). */
    fun isOtherCurrency(suggestion: AiSuggestion, familyCurrency: String): Boolean =
        suggestion.amount.currency != familyCurrency

    /** Un movimiento nunca tiene fecha futura: una fecha propuesta posterior a [today] se cambia por [today]. */
    fun reviewDate(suggestion: AiSuggestion, today: LocalDate): LocalDate =
        if (suggestion.date.isAfter(today)) today else suggestion.date

    /** Vencida desde el mismo instante de `expiresAt`. */
    fun isExpired(suggestion: AiSuggestion, now: Instant): Boolean = !suggestion.expiresAt.isAfter(now)

    /** Pendientes sin vencer, la más reciente primero: vencen a las 24 h, así que `expiresAt` sigue a la creación. */
    fun visiblePending(suggestions: List<AiSuggestion>, now: Instant): List<AiSuggestion> =
        suggestions.filterNot { isExpired(it, now) }.sortedByDescending { it.expiresAt }
}
