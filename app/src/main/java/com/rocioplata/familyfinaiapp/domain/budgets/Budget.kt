package com.rocioplata.familyfinaiapp.domain.budgets

import com.rocioplata.familyfinaiapp.domain.money.Money
import java.time.YearMonth

/** El límite de gasto de una categoría en un mes. Los meses no dependen entre sí (RF-02, RF-03). */
data class Budget(
    val id: String,
    val categoryId: String,
    val month: YearMonth,
    val limit: Money,
)

/** Presupuestos de un mes de una familia; `budgets` es nulo mientras no haya valor válido (ni caché ni backend). */
data class BudgetsData(
    val budgets: List<Budget>? = null,
    /** La última descarga completa del mes tiene más de 24 h. */
    val isStale: Boolean = false,
)

/** Datos de un alta (RF-02). La moneda del monto es la de la familia. */
data class NewBudget(
    val categoryId: String,
    val month: YearMonth,
    val limit: Money,
)

/** Resultado de copiar el mes anterior (RF-04). */
data class BudgetsCopy(
    val budgets: List<Budget>,
    /** Presupuestos del mes anterior que no se copiaron por ser de categorías archivadas. */
    val omittedArchivedCount: Int,
)
