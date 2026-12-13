package com.rocioplata.familyfinaiapp.ui.proposals

import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import java.time.YearMonth

/** Qué pasó con una fila al tocar «Crear» (RF-10, RF-11). */
sealed interface BudgetRowResult {
    data object Created : BudgetRowResult

    /** El mes ya tenía presupuesto para la categoría (lo creó otro miembro o se creó desde Presupuestos). */
    data object Skipped : BudgetRowResult

    /** Se puede reintentar. */
    data class Failed(val failure: BudgetFailure) : BudgetRowResult
}

/** Una categoría propuesta: su límite editable y si se incluye. */
data class BudgetProposalRow(
    val category: Category,
    val amountText: String,
    val initialAmountText: String,
    val checked: Boolean = true,
    val amountError: AmountError? = null,
    val result: BudgetRowResult? = null,
    /** El mes recibió un presupuesto para la categoría mientras se revisaba (RF-11): no se puede marcar. */
    val alreadyBudgeted: Boolean = false,
) {
    /** Creada u omitida: ya no se puede cambiar. */
    val isSettled: Boolean get() = result == BudgetRowResult.Created || result == BudgetRowResult.Skipped

    /** Se puede marcar y editar. */
    val isEditable: Boolean get() = !isSettled && !alreadyBudgeted

    /** Se enviará al tocar «Crear». */
    val isPending: Boolean get() = checked && isEditable
}

/** Aviso de una sola vez de la revisión. */
sealed interface BudgetProposalNotice {
    /** Sin conexión: no se envió nada (CA-12). */
    data object Offline : BudgetProposalNotice

    /** El mes dejó de ser editable (pasó a ser pasado): no se envió nada. */
    data object MonthNotEditable : BudgetProposalNotice

    data class Failed(val failure: BudgetFailure) : BudgetProposalNotice
}

data class BudgetProposalUiState(
    val month: YearMonth,
    val currency: String,
    val rows: List<BudgetProposalRow>,
    val isCreating: Boolean = false,
    val confirmingDiscard: Boolean = false,
    val notice: BudgetProposalNotice? = null,
) {
    val pendingCount: Int get() = rows.count { it.isPending }

    /** Hubo fallos: el botón dice «Reintentar» y solo envía lo que falta. */
    val isRetry: Boolean get() = rows.any { it.result is BudgetRowResult.Failed }

    val canCreate: Boolean get() = !isCreating && pendingCount > 0
}
