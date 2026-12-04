package com.rocioplata.familyfinaiapp.ui.budgets

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import java.time.YearMonth

/** Una categoría de gasto con su posición entre las de gasto (color de respaldo). */
data class BudgetCategoryOption(val category: Category, val colorPosition: Int)

sealed interface BudgetFormTarget {
    data object Create : BudgetFormTarget

    /** Cambiar el monto de [budget] o quitarlo (RF-03, RF-05). */
    data class Change(val budget: Budget) : BudgetFormTarget
}

/** El diálogo abierto (RF-02, RF-03, RF-05). Vive en el ViewModel: sobrevive a recrear la pantalla. */
data class BudgetFormState(
    val target: BudgetFormTarget,
    /** Mes que se veía al abrirlo. */
    val month: YearMonth,
    /** Moneda del monto: la de la familia. */
    val currency: String,
    val categoryId: String?,
    val amountText: String,
    val initialAmountText: String,
    /** Falta elegir la categoría. */
    val categoryMissing: Boolean = false,
    val amountError: AmountError? = null,
    /** Por qué no se pudo guardar o quitar; lo escrito se conserva. */
    val failure: BudgetFailure? = null,
    val isSaving: Boolean = false,
    val isRemoving: Boolean = false,
    val confirmingDiscard: Boolean = false,
    val confirmingRemoval: Boolean = false,
) {
    val isBusy: Boolean get() = isSaving || isRemoving
}

/** El diálogo con lo que depende de las categorías vigentes. */
data class BudgetFormUiState(
    val form: BudgetFormState,
    /** La elegida o la del presupuesto que se cambia; nula si no hay ninguna elegida. */
    val selected: BudgetCategoryOption?,
    /** Las que se pueden elegir al crear (CA-02). */
    val options: List<BudgetCategoryOption>,
)

/** Aviso de una sola vez, sin diálogo abierto. */
sealed interface BudgetsNotice {
    /** El mes del diálogo pasó a ser pasado: no se envió nada (RF-11). */
    data object MonthIsPast : BudgetsNotice

    data class Failed(val failure: BudgetFailure) : BudgetsNotice

    /** Se copió el mes anterior dejando fuera [omitted] de categorías archivadas (RF-04). */
    data class CopiedWithOmissions(val copied: Int, val omitted: Int) : BudgetsNotice

    /** El mes anterior usa otra moneda: los montos no se convierten. */
    data object CopyCurrencyMismatch : BudgetsNotice
}
