package com.rocioplata.familyfinaiapp.domain.budgets

import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.sum
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import java.math.BigDecimal
import java.math.RoundingMode

/** Estado de un presupuesto según lo gastado (RF-06). Gastar exactamente el límite es `NEAR`. */
enum class BudgetStatus { WITHIN, NEAR, EXCEEDED }

/** Un presupuesto con su categoría y lo gastado en ella durante el mes (RF-01). */
data class BudgetRow(
    val budget: Budget,
    val category: Category,
    val spent: Money,
    /** Posición de la categoría entre las de gasto, archivadas incluidas: la que usa el color de respaldo. */
    val colorPosition: Int,
    val status: BudgetStatus,
) {
    /** Límite menos gastado; negativo si se excedió. */
    val remaining: Money get() = budget.limit - spent

    val isArchived: Boolean get() = category.status == CategoryStatus.DEPRECATED

    /** Parte del límite ya gastada, de 0 a 1 como máximo; solo sirve para dibujar la barra. */
    val progress: BigDecimal
        get() = when {
            spent.amountMinor >= budget.limit.amountMinor -> BigDecimal.ONE
            else -> BigDecimal.valueOf(spent.amountMinor)
                .divide(BigDecimal.valueOf(budget.limit.amountMinor), PROGRESS_SCALE, RoundingMode.HALF_UP)
        }

    private companion object {
        const val PROGRESS_SCALE = 4
    }
}

/** Gasto de una categoría sin presupuesto en el mes (RF-12). */
data class UnbudgetedCategory(
    val category: Category,
    val spent: Money,
    val colorPosition: Int,
) {
    val isArchived: Boolean get() = category.status == CategoryStatus.DEPRECATED
}

/** Resumen del mes (RF-07). No tiene estado: el aviso es solo por categoría. */
data class BudgetSummary(
    val budgeted: Money,
    /** Gastado en las categorías con presupuesto. */
    val spent: Money,
    /** Gasto del mes fuera de esas categorías; no se resta de [remaining]. */
    val unbudgeted: Money,
) {
    val remaining: Money get() = budgeted - spent

    /** Todo el gasto del mes: coincide con «Movimientos». */
    val total: Money get() = spent + unbudgeted
}

data class BudgetOverview(
    /** En el orden de las categorías. */
    val rows: List<BudgetRow>,
    /** Solo las categorías con gasto y sin presupuesto, en el orden de las categorías. */
    val unbudgeted: List<UnbudgetedCategory>,
    val summary: BudgetSummary,
)

/** El resumen de un mes o el motivo por el que no se puede calcular. */
sealed interface BudgetOverviewResult {
    data class Valid(val overview: BudgetOverview) : BudgetOverviewResult

    /** Gastos y presupuestos del mes en más de una moneda: no se suman. */
    data object MixedCurrencies : BudgetOverviewResult

    /** Mes sin gastos ni presupuestos y sin moneda de la familia conocida. */
    data object UnknownCurrency : BudgetOverviewResult
}

/**
 * Reglas de los presupuestos de un mes (RF-01, RF-06, RF-07, RF-10, RF-12), puras y con aritmética exacta.
 * [budgets] y [movements] son los de ese mes; [categories], la lista del repositorio, ya ordenada.
 */
object BudgetCalculator {
    private const val NEAR_PERCENT = 80L

    fun overview(
        budgets: List<Budget>,
        movements: List<Movement>,
        categories: List<Category>,
        familyCurrency: String?,
    ): BudgetOverviewResult {
        val expenseCategories = categories.filter { it.type == CategoryType.EXPENSE }
        val knownIds = expenseCategories.mapTo(mutableSetOf()) { it.id }
        // El presupuesto de una categoría que ya no está no se muestra ni suma: el backend lo elimina con ella.
        val byCategory = budgets.filter { it.categoryId in knownIds }.associateBy { it.categoryId }
        val expenses = movements.filter { it.type == MovementType.EXPENSE }

        val currencies = (expenses.map { it.amount.currency } + byCategory.values.map { it.limit.currency }).distinct()
        if (currencies.size > 1) return BudgetOverviewResult.MixedCurrencies
        val currency = currencies.singleOrNull() ?: familyCurrency ?: return BudgetOverviewResult.UnknownCurrency

        val spentByCategory = expenses.groupBy { it.categoryId }
            .mapValues { (_, list) -> list.map { it.amount }.sum(currency) }
        val rows = mutableListOf<BudgetRow>()
        val unbudgeted = mutableListOf<UnbudgetedCategory>()
        expenseCategories.forEachIndexed { position, category ->
            val spent = spentByCategory[category.id] ?: Money.zero(currency)
            val budget = byCategory[category.id]
            when {
                budget != null -> rows += BudgetRow(budget, category, spent, position, statusOf(spent, budget.limit))
                spent.amountMinor > 0 -> unbudgeted += UnbudgetedCategory(category, spent, position)
            }
        }

        val spentInBudgets = rows.map { it.spent }.sum(currency)
        // Por diferencia con el total: así un gasto de una categoría que aún no está en la lista también cuenta.
        val total = expenses.map { it.amount }.sum(currency)
        val summary = BudgetSummary(
            budgeted = rows.map { it.budget.limit }.sum(currency),
            spent = spentInBudgets,
            unbudgeted = total - spentInBudgets,
        )
        return BudgetOverviewResult.Valid(BudgetOverview(rows, unbudgeted, summary))
    }

    private fun statusOf(spent: Money, limit: Money): BudgetStatus = when {
        spent.amountMinor > limit.amountMinor -> BudgetStatus.EXCEEDED
        spent.amountMinor.toBigInteger() * 100.toBigInteger() >=
            limit.amountMinor.toBigInteger() * NEAR_PERCENT.toBigInteger() -> BudgetStatus.NEAR
        else -> BudgetStatus.WITHIN
    }
}
