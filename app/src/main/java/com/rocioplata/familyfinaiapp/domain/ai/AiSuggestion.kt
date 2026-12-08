package com.rocioplata.familyfinaiapp.domain.ai

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import java.time.Instant
import java.time.LocalDate

/**
 * Lo que la IA propone a partir de un texto (RF-02, RF-04). Nunca se guarda como movimiento sin que la persona lo
 * confirme, y vence a las 24 h de crearse (`expiresAt`). Categoría y etiqueta son ids que pueden no estar activos.
 */
data class AiSuggestion(
    val id: String,
    /** Tipo propuesto; al confirmar, el tipo final lo decide la categoría. */
    val type: MovementType,
    /** En la moneda de la familia cuando se creó; puede no coincidir con la actual (CA-19). */
    val amount: Money,
    val categoryId: String?,
    val tagId: String?,
    val date: LocalDate,
    /** El "concepto" propuesto. */
    val title: String?,
    /** De 0 a 1; por debajo de [AiReview.LOW_CONFIDENCE] se avisa en la revisión (RF-06). */
    val confidence: Double,
    val expiresAt: Instant,
    /** El texto que escribió la persona; no aparece en [toString]. */
    val rawText: String,
) {
    override fun toString(): String =
        "AiSuggestion(id=$id, type=$type, amount=$amount, categoryId=$categoryId, tagId=$tagId, date=$date, " +
            "confidence=$confidence, expiresAt=$expiresAt)"
}
