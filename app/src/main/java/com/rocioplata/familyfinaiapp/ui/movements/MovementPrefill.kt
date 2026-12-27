package com.rocioplata.familyfinaiapp.ui.movements

import com.rocioplata.familyfinaiapp.domain.ai.AiReview
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.SuggestedTransfer
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.MoneyInput
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import java.time.LocalDate

/**
 * Valores con los que empieza un alta: al revisar una sugerencia de IA (RF-04 de la 015) o al registrar un recurrente
 * que falta (RF-08 de la 019). Son lo que el descarte da por «sin cambios». Una categoría, etiqueta o medio de pago
 * que ya no está activo lo deja vacío el propio formulario.
 */
data class MovementPrefill(
    val type: MovementType,
    /** Vacío si la sugerencia está en otra moneda que la de la familia (CA-19). */
    val amountText: String,
    val title: String,
    val categoryId: String?,
    val tagId: String?,
    /** Nunca futura: una fecha propuesta posterior a hoy ya llega como hoy (CA-05). */
    val date: LocalDate,
    /** Lo que se muestra de la sugerencia de IA; nulo fuera de una revisión (sin badge «Sugerido por IA» ni avisos). */
    val review: SuggestionReview?,
    /**
     * Medio de pago propuesto. Con [paymentMethodFromHistory] el formulario propone el último usado y, si no sirve, el
     * predeterminado; sin él, solo este medio si está activo (si no, el campo queda vacío).
     */
    val paymentMethodId: String? = null,
    val paymentMethodFromHistory: Boolean = true,
    /** Id de la sugerencia que se revisa: lo será también de la transferencia si se confirma como tal (021). */
    val suggestionId: String? = null,
    /** La sugerencia es una transferencia entre familias: el alta empieza en su formulario (RF-14 de la 021). */
    val transfer: SuggestedTransfer? = null,
) {
    companion object {
        /** Alta de un gasto recurrente que falta (RF-08 de la 019): los datos de su último registro, con la fecha de hoy. */
        fun fromRecurring(proposal: Proposal.MissingRecurring, today: LocalDate) = MovementPrefill(
            type = MovementType.EXPENSE,
            amountText = MoneyInput.format(proposal.lastAmount.amountMinor, Money.fractionDigitsOf(proposal.lastAmount.currency)),
            title = proposal.title,
            categoryId = proposal.category.id,
            tagId = proposal.tagId,
            date = today,
            review = null,
            paymentMethodId = proposal.paymentMethodId,
            paymentMethodFromHistory = false,
        )

        /** [receiptImage]: la foto del recibo si sigue en memoria (RF-05 de la 017); nula desde la lista. */
        fun fromSuggestion(
            suggestion: AiSuggestion,
            familyCurrency: String?,
            today: LocalDate,
            receiptImage: ReceiptImage? = null,
        ): MovementPrefill {
            val otherCurrency = familyCurrency != null && AiReview.isOtherCurrency(suggestion, familyCurrency)
            return MovementPrefill(
                // El dinero que sale de la familia es un gasto en ella, y el que entra, un ingreso.
                type = when (suggestion.transfer?.direction) {
                    TransferDirection.OUT -> MovementType.EXPENSE
                    TransferDirection.IN -> MovementType.INCOME
                    null -> suggestion.type
                },
                amountText = if (otherCurrency) {
                    ""
                } else {
                    MoneyInput.format(suggestion.amount.amountMinor, Money.fractionDigitsOf(suggestion.amount.currency))
                },
                title = suggestion.title.orEmpty(),
                categoryId = suggestion.categoryId,
                tagId = suggestion.tagId,
                date = AiReview.reviewDate(suggestion, today),
                review = SuggestionReview(
                    reference = when (val input = suggestion.input) {
                        is SuggestionInput.Text -> ReviewReference.Text(input.rawText)
                        is SuggestionInput.Receipt -> ReviewReference.Receipt(input.merchantName, receiptImage)
                    },
                    lowConfidence = AiReview.isLowConfidence(suggestion),
                    otherCurrency = otherCurrency,
                ),
                suggestionId = suggestion.id,
                transfer = suggestion.transfer,
            )
        }
    }
}

/** Lo que el formulario muestra de la sugerencia que se revisa (RF-04, RF-06, CA-19). */
data class SuggestionReview(
    val reference: ReviewReference,
    val lowConfidence: Boolean,
    val otherCurrency: Boolean,
) {
    override fun toString(): String = "SuggestionReview(lowConfidence=$lowConfidence, otherCurrency=$otherCurrency)"
}

/** Lo que se envió a la IA, como referencia en la revisión: el texto o el recibo (RF-05 de la 017). */
sealed interface ReviewReference {
    data class Text(val rawText: String) : ReviewReference {
        override fun toString(): String = "Text(length=${rawText.length})"
    }

    /** [image] es nula si la foto ya no está en memoria (abierta desde la lista de pendientes). */
    data class Receipt(val merchantName: String, val image: ReceiptImage?) : ReviewReference {
        override fun toString(): String = "Receipt(hasImage=${image != null})"
    }
}

/** Resultado de guardar un alta por otra vía que [com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository.createMovement]. */
sealed interface MovementSubmitResult {
    data object Success : MovementSubmitResult

    data class Failure(val failure: MovementFailure) : MovementSubmitResult

    /** Lo que se revisaba ya no existe (una sugerencia vencida, descartada o ya resuelta). */
    data object Gone : MovementSubmitResult
}
