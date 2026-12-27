package com.rocioplata.familyfinaiapp.ui.movements

import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.ui.transfers.TransferPrefill
import java.time.LocalDate

/**
 * Lo escrito en un alta al pasar de «Gasto» o «Ingreso» a «Transferencia» y al revés (021): los datos comunes y lo elegido
 * en la familia activa. [paymentMethodId] es solo el que eligió la persona: el propuesto es distinto en cada formulario.
 */
data class MovementDraft(
    /** «Gasto» equivale a que el dinero sale de la familia activa e «Ingreso», a que entra en ella. */
    val type: MovementType,
    val amountText: String,
    val title: String,
    val note: String,
    val date: LocalDate,
    val categoryId: String?,
    val tagId: String?,
    val paymentMethodId: String?,
) {
    /** Sin concepto, observaciones ni monto. */
    override fun toString(): String = "MovementDraft(type=$type)"

    companion object {
        fun blank(date: LocalDate) = MovementDraft(MovementType.EXPENSE, "", "", "", date, null, null, null)
    }
}

/**
 * Paso al formulario de transferencia. [transferId] es el mismo mientras el alta siga abierta, aunque se cambie de tipo y se
 * vuelva: reintentar no puede registrarla dos veces (CA-08). [entry] cambia en cada paso, para empezar desde [draft].
 */
data class TransferEntry(
    val transferId: String,
    val entry: Int,
    val draft: MovementDraft,
    /** Al revisar una sugerencia de IA: lo que propone para la otra familia y su cabecera; nulo en un alta a mano. */
    val prefill: TransferPrefill? = null,
    /** Al registrar una transferencia frecuente que falta: de dónde salen los datos (RF-20); nulo en los demás casos. */
    val frequent: Proposal.MissingTransfer? = null,
)
