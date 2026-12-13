package com.rocioplata.familyfinaiapp.domain.assistant

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.dashboard.MonthComparison
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.Variation
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import java.time.LocalDate

/** Un hallazgo de «Lo destacado del mes» (RF-02), calculado en la app con los datos del mes en curso. */
sealed interface Highlight {
    /** Lo gastado en la categoría supera el límite del mes. */
    data class BudgetExceeded(val category: Category, val spent: Money, val limit: Money) : Highlight {
        val exceededBy: Money get() = spent - limit
    }

    /** Lo gastado llega al 80 % del límite o más, sin superarlo (RF-06 de la 013). */
    data class BudgetNear(val category: Category, val spent: Money, val limit: Money) : Highlight {
        val remaining: Money get() = limit - spent
    }

    /**
     * Al ritmo de lo gastado hasta hoy, la categoría superará su límite antes de fin de mes (RF-14 de la 019). Solo
     * para presupuestos que aún no están excedidos ni cerca. [reachDay] es el día del mes en que, a ese ritmo, se
     * alcanza el límite; [projected], lo que se gastaría en todo el mes.
     */
    data class BudgetProjected(
        val category: Category,
        val spent: Money,
        val limit: Money,
        val projected: Money,
        val reachDay: Int,
    ) : Highlight

    /**
     * Gastos e ingresos del mes en curso. Cada comparación con el mes anterior es la del chip del dashboard (del día 1
     * a hoy en los dos meses) y es nula cuando el dashboard no la muestra.
     */
    data class MonthTotals(
        val expenses: Money,
        val income: Money,
        val expenseComparison: MonthComparison?,
        val incomeComparison: MonthComparison?,
    ) : Highlight

    /** Una categoría de gasto que cambió de forma relevante respecto al mes anterior, en el mismo tramo de días. */
    data class CategoryVariation(
        val category: Category,
        val current: Money,
        val previous: Money,
        val variation: Variation,
    ) : Highlight

    /** El gasto de mayor monto del mes; [category] es nula si no está en la lista de categorías. */
    data class LargestExpense(val movement: Movement, val category: Category?) : Highlight
}

/** Datos del mes en curso para calcular los hallazgos. */
data class HighlightsInput(
    /** Movimientos del mes de [today]. */
    val current: List<Movement>,
    /** Movimientos del mes anterior; nulo si no hay datos. */
    val previous: List<Movement>?,
    /** Presupuestos del mes de [today]; nulo si no hay datos. */
    val budgets: List<Budget>?,
    /** Categorías de la familia, archivadas incluidas, en el orden de la gestión. */
    val categories: List<Category>,
    val familyCurrency: String?,
    val today: LocalDate,
)
