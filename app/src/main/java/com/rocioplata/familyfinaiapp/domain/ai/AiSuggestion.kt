package com.rocioplata.familyfinaiapp.domain.ai

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import java.time.Instant
import java.time.LocalDate

/**
 * Lo que la IA propone a partir de un texto (RF-02, RF-04 de la 015) o de la foto de un recibo (017). Nunca se guarda como movimiento sin que la persona lo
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
    /** De dónde salió: el texto que escribió la persona o el recibo; no aparece en [toString]. */
    val input: SuggestionInput,
    /** El texto mueve dinero entre esta familia y otra de la persona (RF-13 de la 021); nula en un movimiento normal. */
    val transfer: SuggestedTransfer? = null,
) {
    override fun toString(): String =
        "AiSuggestion(id=$id, type=$type, amount=$amount, categoryId=$categoryId, tagId=$tagId, date=$date, " +
            "confidence=$confidence, expiresAt=$expiresAt, input=$input, transfer=$transfer)"
}

/** Transferencia que propone la IA; tipo, categoría y etiqueta de la sugerencia son los de la familia que la pidió. */
data class SuggestedTransfer(
    /** Visto desde la familia que la pidió. */
    val direction: TransferDirection,
    /** Nula si no se pudo elegir la otra familia; [issue] dice por qué (RF-16 de la 021). */
    val counterpartFamilyId: String?,
    val issue: TransferIssue? = null,
)

enum class TransferIssue {
    /** Nombró varias, hay dos con ese nombre o la persona ya no pertenece a ella. */
    AMBIGUOUS_FAMILY,
    OTHER_CURRENCY,
}

/** Origen de una sugerencia (RF-08 de la 017): qué se envió a la IA. */
sealed interface SuggestionInput {
    /** El texto que escribió o dictó la persona. */
    data class Text(val rawText: String) : SuggestionInput {
        override fun toString(): String = "Text(length=${rawText.length})"
    }

    /** La foto de un recibo; la imagen no existe en el backend, solo el comercio que leyó la IA. */
    data class Receipt(val merchantName: String) : SuggestionInput {
        override fun toString(): String = "Receipt"
    }
}
