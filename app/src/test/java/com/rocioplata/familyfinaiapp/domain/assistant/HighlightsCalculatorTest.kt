package com.rocioplata.familyfinaiapp.domain.assistant

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.dashboard.DashboardCalculator
import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class HighlightsCalculatorTest {
    private var nextId = 0
    private val today = LocalDate.of(2026, 12, 12)

    private fun category(
        id: String,
        type: CategoryType = CategoryType.EXPENSE,
        status: CategoryStatus = CategoryStatus.ACTIVE,
    ) = Category(id, type, "Cat $id", null, status, emptyList())

    private fun movement(
        day: LocalDate,
        amount: Long,
        type: MovementType = MovementType.EXPENSE,
        categoryId: String = "food",
        currency: String = "CLP",
        createdAt: Instant = Instant.EPOCH,
    ) = Movement(
        id = "m-${nextId++}", type = type, amount = Money(amount, currency), categoryId = categoryId, tagId = null,
        paymentMethodId = "p-1", title = "Movimiento $nextId", note = null, date = day, recordedBy = "u-1",
        createdAt = createdAt,
    )

    private fun thisMonth(day: Int, amount: Long, type: MovementType = MovementType.EXPENSE, categoryId: String = "food", currency: String = "CLP", createdAt: Instant = Instant.EPOCH) =
        movement(today.withDayOfMonth(day), amount, type, categoryId, currency, createdAt)

    private fun lastMonth(day: Int, amount: Long, type: MovementType = MovementType.EXPENSE, categoryId: String = "food", currency: String = "CLP") =
        movement(today.minusMonths(1).withDayOfMonth(day), amount, type, categoryId, currency)

    private fun budget(categoryId: String, limit: Long, currency: String = "CLP") =
        Budget("b-$categoryId", categoryId, YearMonth.from(today), Money(limit, currency))

    private val categories = listOf(
        category("food"), category("home"), category("fun"), category("old", status = CategoryStatus.DEPRECATED),
        category("salary", type = CategoryType.INCOME),
    )

    private fun highlights(
        current: List<Movement>,
        previous: List<Movement>? = emptyList(),
        budgets: List<Budget>? = emptyList(),
        familyCurrency: String? = "CLP",
        at: LocalDate = today,
    ) = HighlightsCalculator.highlights(HighlightsInput(current, previous, budgets, categories, familyCurrency, at))

    private inline fun <reified T : Highlight> List<Highlight>.only(): List<T> = filterIsInstance<T>()

    // --- Totales del mes (RF-02, CA-01) ---

    @Test
    fun totales_comparanComoElDashboard_delDia1aHoy() {
        val current = listOf(thisMonth(3, 120_000), thisMonth(10, 30_000), thisMonth(2, 900_000, MovementType.INCOME, "salary"))
        // El gasto del día 20 del mes anterior queda fuera del tramo (hoy es 12).
        val previous = listOf(lastMonth(5, 100_000), lastMonth(20, 500_000), lastMonth(1, 1_000_000, MovementType.INCOME, "salary"))

        val totals = highlights(current, previous).only<Highlight.MonthTotals>().single()

        assertEquals(Money(150_000, "CLP"), totals.expenses)
        assertEquals(Money(900_000, "CLP"), totals.income)
        val month = YearMonth.from(today)
        assertEquals(DashboardCalculator.comparison(current, previous, MovementType.EXPENSE, month, today, "CLP"), totals.expenseComparison)
        assertEquals(DashboardCalculator.comparison(current, previous, MovementType.INCOME, month, today, "CLP"), totals.incomeComparison)
        assertEquals(BigDecimal("50.0"), totals.expenseComparison!!.variationPercent)
        assertEquals(BigDecimal("-10.0"), totals.incomeComparison!!.variationPercent)
    }

    @Test
    fun totales_elDia31_comparanConElMesAnteriorCompletoDe30Dias() {
        val dec31 = LocalDate.of(2026, 12, 31)
        val current = listOf(movement(dec31, 200_000))
        val previous = listOf(movement(LocalDate.of(2026, 11, 30), 100_000))

        val totals = highlights(current, previous, at = dec31).only<Highlight.MonthTotals>().single()

        assertEquals(BigDecimal("100.0"), totals.expenseComparison!!.variationPercent)
    }

    @Test
    fun totales_sinMesAnterior_otraMonedaOBaseCero_noTienenComparacion() {
        val current = listOf(thisMonth(3, 100_000), thisMonth(4, 50_000, MovementType.INCOME, "salary"))

        listOf(
            null,
            listOf(lastMonth(3, 80_000, currency = "USD")),
            listOf(lastMonth(3, 80_000)),
        ).forEach { previous ->
            val totals = highlights(current, previous).only<Highlight.MonthTotals>().single()
            assertEquals(Money(100_000, "CLP"), totals.expenses)
            assertNull(totals.incomeComparison)
            if (previous?.first()?.amount?.currency != "CLP") assertNull(totals.expenseComparison)
        }
        // Con el gasto anterior en CLP sí hay comparación de gastos, pero no de ingresos (base 0).
        assertNotNull(highlights(current, listOf(lastMonth(3, 80_000))).only<Highlight.MonthTotals>().single().expenseComparison)
    }

    @Test
    fun sinMovimientosDelMes_noHayHallazgos() {
        assertTrue(highlights(emptyList(), listOf(lastMonth(3, 80_000))).isEmpty())
    }

    // --- Variación por categoría (RF-02, CA-02) ---

    private fun variations(current: List<Movement>, previous: List<Movement>?) =
        highlights(current, previous).only<Highlight.CategoryVariation>()

    @Test
    fun variacion_desde20PorCiento_entra_y19coma9_no() {
        // Gasto anterior del tramo: 200.000 (el 5 % es 10.000).
        val previous = listOf(lastMonth(2, 100_000, categoryId = "food"), lastMonth(3, 100_000, categoryId = "home"))
        val current = listOf(thisMonth(2, 120_000, categoryId = "food"), thisMonth(3, 119_900, categoryId = "home"))

        val result = variations(current, previous)

        assertEquals(listOf("food"), result.map { it.category.id })
        assertEquals(BigDecimal("20.0"), result.single().variation.percent)
        assertEquals(Money(120_000, "CLP"), result.single().current)
        assertEquals(Money(100_000, "CLP"), result.single().previous)
    }

    @Test
    fun variacion_conDiferenciaJustoEnEl5PorCiento_noEntra_yPorEncima_si() {
        // Gasto anterior del tramo: 1.000.000 (el 5 % es 50.000).
        val previous = listOf(lastMonth(2, 100_000, categoryId = "food"), lastMonth(3, 900_000, categoryId = "home"))
        val home = thisMonth(3, 900_000, categoryId = "home")

        assertTrue(variations(listOf(thisMonth(2, 150_000, categoryId = "food"), home), previous).isEmpty())
        assertEquals(1, variations(listOf(thisMonth(2, 150_001, categoryId = "food"), home), previous).size)
    }

    @Test
    fun variacion_sinGastoAnteriorEnLaCategoria_noHayBase() {
        val previous = listOf(lastMonth(2, 100_000, categoryId = "food"))
        val current = listOf(thisMonth(2, 100_000, categoryId = "food"), thisMonth(3, 300_000, categoryId = "fun"))

        assertTrue(variations(current, previous).isEmpty())
    }

    @Test
    fun variacion_deUnaArchivadaQueBaja_esFavorable() {
        val previous = listOf(lastMonth(2, 100_000, categoryId = "old"), lastMonth(3, 100_000, categoryId = "food"))
        val current = listOf(thisMonth(3, 100_000, categoryId = "food"))

        val result = variations(current, previous).single()

        assertEquals("old", result.category.id)
        assertEquals(Money(0, "CLP"), result.current)
        assertEquals(BigDecimal("-100.0"), result.variation.percent)
        assertEquals(ChangeDirection.DOWN, result.variation.direction)
        assertEquals(ChangeOutcome.FAVORABLE, result.variation.outcome)
    }

    @Test
    fun variacion_cuentaSoloDelDia1aHoy() {
        // El gasto del día 20 del mes anterior no cuenta: food pasa de 100.000 a 200.000 en el tramo.
        val previous = listOf(lastMonth(2, 100_000, categoryId = "food"), lastMonth(20, 100_000, categoryId = "food"))
        val current = listOf(thisMonth(2, 200_000, categoryId = "food"))

        assertEquals(BigDecimal("100.0"), variations(current, previous).single().variation.percent)
    }

    @Test
    fun variacion_sinMesAnteriorOConOtraMoneda_noHay() {
        val current = listOf(thisMonth(2, 500_000, categoryId = "food"))

        assertTrue(variations(current, null).isEmpty())
        assertTrue(variations(current, listOf(lastMonth(2, 100, categoryId = "food", currency = "USD"))).isEmpty())
    }

    @Test
    fun variaciones_ordenadasPorMayorDiferencia() {
        val previous = listOf(lastMonth(2, 100_000, categoryId = "food"), lastMonth(3, 100_000, categoryId = "home"))
        val current = listOf(thisMonth(2, 150_000, categoryId = "food"), thisMonth(3, 300_000, categoryId = "home"))

        assertEquals(listOf("home", "food"), variations(current, previous).map { it.category.id })
    }

    @Test
    fun variacion_noIncluyeIngresos() {
        val previous = listOf(lastMonth(2, 100_000, MovementType.INCOME, "salary"))
        val current = listOf(thisMonth(2, 500_000, MovementType.INCOME, "salary"))

        assertTrue(variations(current, previous).isEmpty())
    }

    // --- Presupuestos (RF-02, CA-03) ---

    @Test
    fun presupuestos_excedidoYAl80PorCientoExacto_conLoQueQuedaOSeExcede() {
        val current = listOf(thisMonth(2, 120_000, categoryId = "food"), thisMonth(3, 80_000, categoryId = "home"), thisMonth(4, 10_000, categoryId = "fun"))
        val budgets = listOf(budget("food", 100_000), budget("home", 100_000), budget("fun", 100_000))

        val result = highlights(current, budgets = budgets)

        val exceeded = result.only<Highlight.BudgetExceeded>().single()
        assertEquals("food", exceeded.category.id)
        assertEquals(Money(20_000, "CLP"), exceeded.exceededBy)
        val near = result.only<Highlight.BudgetNear>().single()
        assertEquals("home", near.category.id)
        assertEquals(Money(20_000, "CLP"), near.remaining)
    }

    @Test
    fun presupuestos_gastarElLimiteExacto_esCerca() {
        val result = highlights(listOf(thisMonth(2, 100_000, categoryId = "food")), budgets = listOf(budget("food", 100_000)))

        assertEquals(Money(0, "CLP"), result.only<Highlight.BudgetNear>().single().remaining)
        assertTrue(result.only<Highlight.BudgetExceeded>().isEmpty())
    }

    @Test
    fun presupuestos_conMonedasMezcladasOSinDatos_noHay() {
        val current = listOf(thisMonth(2, 120_000, categoryId = "food"))

        assertTrue(highlights(current, budgets = listOf(budget("food", 10, "USD"))).only<Highlight.BudgetExceeded>().isEmpty())
        assertTrue(highlights(current, budgets = null).only<Highlight.BudgetExceeded>().isEmpty())
    }

    // --- Mayor gasto (RF-02, CA-04) ---

    @Test
    fun mayorGasto_elDeMayorMonto_conSuCategoria() {
        val big = thisMonth(5, 90_000, categoryId = "home")
        val current = listOf(thisMonth(2, 10_000), big, thisMonth(3, 500_000, MovementType.INCOME, "salary"))

        val result = highlights(current).only<Highlight.LargestExpense>().single()

        assertEquals(big, result.movement)
        assertEquals("home", result.category?.id)
    }

    @Test
    fun mayorGasto_conEmpate_elRegistradoMasTarde() {
        val first = thisMonth(2, 50_000, createdAt = Instant.parse("2026-12-02T10:00:00Z"))
        val later = thisMonth(1, 50_000, createdAt = Instant.parse("2026-12-03T10:00:00Z"))

        assertEquals(later, highlights(listOf(first, later)).only<Highlight.LargestExpense>().single().movement)
    }

    @Test
    fun mayorGasto_deUnaCategoriaQueNoEstaEnLaLista_noTieneCategoria() {
        val result = highlights(listOf(thisMonth(2, 50_000, categoryId = "unknown"))).only<Highlight.LargestExpense>().single()

        assertNull(result.category)
    }

    @Test
    fun mayorGasto_sinGastos_noHay() {
        assertTrue(highlights(listOf(thisMonth(2, 50_000, MovementType.INCOME, "salary"))).only<Highlight.LargestExpense>().isEmpty())
    }

    // --- Orden y máximo (RF-03, CA-05) y vacío (RF-04, CA-06) ---

    @Test
    fun orden_fijo_yComoMucho5() {
        val ids = listOf("food", "home", "fun")
        val previous = ids.map { lastMonth(2, 100_000, categoryId = it) }
        // food excedido, home cerca, fun sube: totales + 3 variaciones + mayor gasto superan el máximo.
        val current = listOf(
            thisMonth(2, 300_000, categoryId = "food"),
            thisMonth(2, 250_000, categoryId = "home"),
            thisMonth(2, 200_000, categoryId = "fun"),
        )
        val budgets = listOf(budget("food", 200_000), budget("home", 300_000))

        val result = highlights(current, previous, budgets)

        assertEquals(HighlightsCalculator.MAX_HIGHLIGHTS, result.size)
        assertTrue(result[0] is Highlight.BudgetExceeded)
        assertTrue(result[1] is Highlight.BudgetNear)
        assertTrue(result[2] is Highlight.MonthTotals)
        assertEquals(listOf("food", "home"), result.drop(3).map { (it as Highlight.CategoryVariation).category.id })
    }

    @Test
    fun orden_conPocos_elMayorGastoAlFinal() {
        val result = highlights(listOf(thisMonth(2, 50_000)))

        assertTrue(result[0] is Highlight.MonthTotals)
        assertTrue(result.last() is Highlight.LargestExpense)
        assertEquals(2, result.size)
    }

    @Test
    fun sinMovimientosDelMes_conPresupuestos_noHayHallazgos() {
        assertTrue(highlights(emptyList(), budgets = listOf(budget("food", 100_000))).isEmpty())
    }

    @Test
    fun totales_conMonedasMezcladasEnElMes_noSeMuestran() {
        val current = listOf(thisMonth(3, 100_000), thisMonth(4, 50, currency = "USD"))

        assertTrue(highlights(current).only<Highlight.MonthTotals>().isEmpty())
    }
}
