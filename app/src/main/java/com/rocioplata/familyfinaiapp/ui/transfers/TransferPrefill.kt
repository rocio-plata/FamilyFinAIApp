package com.rocioplata.familyfinaiapp.ui.transfers

import com.rocioplata.familyfinaiapp.domain.ai.TransferIssue
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.ui.movements.MovementDraft
import com.rocioplata.familyfinaiapp.ui.movements.MovementPrefill
import com.rocioplata.familyfinaiapp.ui.movements.ReviewReference
import com.rocioplata.familyfinaiapp.ui.movements.SuggestionReview

/**
 * Revisión de una sugerencia de IA en el formulario de transferencia (RF-14 a RF-16 de la 021), también cuando se sugirió un
 * gasto o un ingreso y la persona cambió el tipo.
 */
data class TransferPrefill(
    /** Lo propuesto, aunque la persona ya lo haya cambiado: lo que el descarte da por «sin cambios». */
    val start: MovementDraft,
    val counterpartFamilyId: String?,
    val issue: TransferIssue?,
    val review: SuggestionReview,
) {
    override fun toString(): String = "TransferPrefill(issue=$issue)"

    companion object {
        /** Nula si no se revisa una sugerencia de texto: un recibo o un recurrente no pueden ser transferencias (RF-01). */
        fun fromSuggestion(prefill: MovementPrefill): TransferPrefill? {
            val review = prefill.review?.takeIf { it.reference is ReviewReference.Text } ?: return null
            return TransferPrefill(
                start = MovementDraft(
                    type = prefill.type,
                    amountText = prefill.amountText,
                    title = prefill.title,
                    note = "",
                    date = prefill.date,
                    categoryId = prefill.categoryId,
                    tagId = prefill.tagId,
                    paymentMethodId = null,
                ),
                counterpartFamilyId = prefill.transfer?.counterpartFamilyId,
                issue = prefill.transfer?.issue,
                review = review,
            )
        }
    }
}

/** Resultado de guardar un alta por otra vía que `TransfersRepository.createTransfer`: confirmar una sugerencia. */
sealed interface TransferSubmitResult {
    data object Success : TransferSubmitResult

    data class Failure(val failure: TransferFailure) : TransferSubmitResult

    /** La sugerencia venció, se descartó o ya se resolvió. */
    data object Gone : TransferSubmitResult
}
