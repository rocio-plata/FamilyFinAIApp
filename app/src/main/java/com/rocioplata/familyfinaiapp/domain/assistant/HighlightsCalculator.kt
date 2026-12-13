package com.rocioplata.familyfinaiapp.domain.assistant

import com.rocioplata.familyfinaiapp.domain.budgets.BudgetCalculator
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetOverviewResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetStatus
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.dashboard.DashboardCalculator
import com.rocioplata.familyfinaiapp.domain.dashboard.MonthTotalsResult
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.sum
import com.rocioplata.familyfinaiapp.domain.money.variationOf
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/**
 * «Lo destacado del mes» (RF-01 a RF-04 de la 018), puro y con aritmética exacta. Reutiliza las reglas del dashboard
 * y de Presupuestos para que las cifras coincidan con las de esas pantallas.
 */
object HighlightsCalculator {
    /** Una variación por categoría es relevante desde este porcentaje (en valor absoluto, ya redondeado)… */
    private val MIN_VARIATION_PERCENT = BigDecimal(20)

    /** …y si la diferencia supera esta parte (1/20 = 5 %) del gasto del mes anterior en el mismo tramo. */
    private const val MIN_SHARE_DIVISOR = 20L

    /** La proyección de un presupuesto se calcula desde este día del mes (P-09 de la 019). */
    const val MIN_PROJECTION_DAY = 7

    /** Máximo de hallazgos que se muestran (RF-03). */
    const val MAX_HIGHLIGHTS = 5

    /**
     * Hallazgos en el orden fijo de RF-03 (presupuestos excedidos, presupuestos cerca, proyecciones de la 019, totales
     * del mes, variaciones por categoría y mayor gasto), como mucho [MAX_HIGHLIGHTS]. Vacía si el mes no tiene movimientos: sin gasto no hay
     * presupuestos excedidos ni cerca.
     */
    fun highlights(input: HighlightsInput): List<Highlight> {
        val totals = monthTotals(input)
        val budgets = budgetHighlights(input)
        return (
            budgets.filterIsInstance<Highlight.BudgetExceeded>() +
                budgets.filterIsInstance<Highlight.BudgetNear>() +
                budgets.filterIsInstance<Highlight.BudgetProjected>().sortedBy { it.reachDay } +
                listOfNotNull(totals) +
                categoryVariations(input, totals) +
                listOfNotNull(largestExpense(input, totals))
            ).take(MAX_HIGHLIGHTS)
    }

    /** Con las reglas de Presupuestos (013), en el orden de las categorías; con monedas mezcladas, ninguno. */
    private fun budgetHighlights(input: HighlightsInput): List<Highlight> {
        val budgets = input.budgets ?: return emptyList()
        val overview = (
            BudgetCalculator.overview(budgets, input.current, input.categories, input.familyCurrency)
                as? BudgetOverviewResult.Valid
            )?.overview ?: return emptyList()
        return overview.rows.mapNotNull { row ->
            when (row.status) {
                BudgetStatus.EXCEEDED -> Highlight.BudgetExceeded(row.category, row.spent, row.budget.limit)
                BudgetStatus.NEAR -> Highlight.BudgetNear(row.category, row.spent, row.budget.limit)
                BudgetStatus.WITHIN -> projection(row.category, row.spent, row.budget.limit, input.today)
            }
        }
    }

    /**
     * Ritmo lineal desde el día [MIN_PROJECTION_DAY] (RF-14 de la 019): lo gastado hasta hoy (incluido) por los días del
     * mes. Solo si lo proyectado supera el límite; redondeos hacia arriba y sin `Double`.
     */
    private fun projection(category: Category, spent: Money, limit: Money, today: LocalDate): Highlight.BudgetProjected? {
        val day = today.dayOfMonth.toLong()
        if (day < MIN_PROJECTION_DAY || spent.amountMinor <= 0) return null
        val projected = ceilDiv(Math.multiplyExact(spent.amountMinor, today.lengthOfMonth().toLong()), day)
        if (projected <= limit.amountMinor) return null
        val reachDay = ceilDiv(Math.multiplyExact(limit.amountMinor, day), spent.amountMinor)
        return Highlight.BudgetProjected(category, spent, limit, Money(projected, spent.currency), reachDay.toInt())
    }

    private fun ceilDiv(dividend: Long, divisor: Long): Long = -Math.floorDiv(-dividend, divisor)

    /** El gasto de mayor monto; con empate, el registrado más tarde. Solo con los totales del mes (una moneda). */
    private fun largestExpense(input: HighlightsInput, totals: Highlight.MonthTotals?): Highlight.LargestExpense? {
        if (totals == null) return null
        val largest = input.current.filter { it.type == MovementType.EXPENSE }
            .maxWithOrNull(compareBy<Movement> { it.amount.amountMinor }.thenBy { it.createdAt }) ?: return null
        return Highlight.LargestExpense(largest, input.categories.firstOrNull { it.id == largest.categoryId })
    }

    /** Solo si hay movimientos en el mes; con movimientos en más de una moneda no se suma (como el dashboard). */
    private fun monthTotals(input: HighlightsInput): Highlight.MonthTotals? {
        if (input.current.isEmpty()) return null
        val totals = (DashboardCalculator.monthTotals(input.current, input.familyCurrency) as? MonthTotalsResult.Valid)
            ?.totals ?: return null
        val currency = totals.expenses.currency
        val month = YearMonth.from(input.today)
        fun comparisonOf(type: MovementType) =
            DashboardCalculator.comparison(input.current, input.previous, type, month, input.today, currency)
        return Highlight.MonthTotals(
            expenses = totals.expenses,
            income = totals.income,
            expenseComparison = comparisonOf(MovementType.EXPENSE),
            incomeComparison = comparisonOf(MovementType.INCOME),
        )
    }

    /**
     * Categorías de gasto (activas o archivadas) cuyo gasto del día 1 a hoy cambió al menos un 20 % respecto al mismo
     * tramo del mes anterior y en más del 5 % del gasto total de ese tramo; la de mayor diferencia primero. Sin gasto
     * anterior en la categoría no hay base. Sin totales del mes o con el anterior en otra moneda no hay variaciones,
     * como no hay comparación en el dashboard.
     */
    private fun categoryVariations(input: HighlightsInput, totals: Highlight.MonthTotals?): List<Highlight.CategoryVariation> {
        val currency = totals?.expenses?.currency ?: return emptyList()
        val previous = input.previous ?: return emptyList()
        if (previous.any { it.amount.currency != currency }) return emptyList()

        val lastDay = input.today.dayOfMonth
        fun List<Movement>.expensesByCategory() = filter { it.type == MovementType.EXPENSE && it.date.dayOfMonth <= lastDay }
            .groupBy { it.categoryId }
            .mapValues { (_, list) -> list.map { it.amount }.sum(currency) }
        val currentByCategory = input.current.expensesByCategory()
        val previousByCategory = previous.expensesByCategory()
        val previousTotal = previousByCategory.values.sumOf { it.amountMinor }

        return input.categories.filter { it.type == CategoryType.EXPENSE }.mapNotNull { category ->
            val before = previousByCategory[category.id] ?: return@mapNotNull null
            val now = currentByCategory[category.id] ?: Money.zero(currency)
            val variation = variationOf(now, before, higherIsBetter = false) ?: return@mapNotNull null
            val difference = abs(now.amountMinor - before.amountMinor)
            val relevant = variation.percent.abs() >= MIN_VARIATION_PERCENT &&
                difference.toBigInteger() * MIN_SHARE_DIVISOR.toBigInteger() > previousTotal.toBigInteger()
            if (relevant) Highlight.CategoryVariation(category, now, before, variation) else null
        }.sortedByDescending { abs(it.current.amountMinor - it.previous.amountMinor) }
    }
}
