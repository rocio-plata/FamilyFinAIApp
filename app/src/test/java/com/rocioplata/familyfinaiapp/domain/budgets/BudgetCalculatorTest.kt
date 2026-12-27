package com.rocioplata.familyfinaiapp.domain.budgets

import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.movements.TransferLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class BudgetCalculatorTest {
    private val month = YearMonth.of(2026, 12)
    private var nextId = 0

    private fun clp(amount: Long) = Money(amount, "CLP")

    private fun category(
        id: String,
        type: CategoryType = CategoryType.EXPENSE,
        status: CategoryStatus = CategoryStatus.ACTIVE,
    ) = Category(id, type, "Cat $id", null, status, emptyList())

    private fun budget(categoryId: String, limit: Long, currency: String = "CLP") =
        Budget("b-$categoryId", categoryId, month, Money(limit, currency))

    private fun movement(
        categoryId: String,
        amount: Long,
        type: MovementType = MovementType.EXPENSE,
        currency: String = "CLP",
    ) = Movement(
        id = "m-${nextId++}", type = type, amount = Money(amount, currency), categoryId = categoryId, tagId = null,
        paymentMethodId = "p-1", title = "x", note = null, date = LocalDate.of(2026, 12, 5), recordedBy = "u-1",
        createdAt = Instant.EPOCH,
    )

    private fun overview(
        budgets: List<Budget>,
        movements: List<Movement>,
        categories: List<Category>,
        currency: String? = "CLP",
    ) = (BudgetCalculator.overview(budgets, movements, categories, currency) as BudgetOverviewResult.Valid).overview

    private fun statusFor(spent: Long, limit: Long = 100) =
        overview(listOf(budget("a", limit)), listOf(movement("a", spent)), listOf(category("a"))).rows.single().status

    @Test
    fun estados_en79_80_100_yMasDe100PorCiento() {
        assertEquals(BudgetStatus.WITHIN, statusFor(79))
        assertEquals(BudgetStatus.NEAR, statusFor(80))
        assertEquals(BudgetStatus.NEAR, statusFor(100))
        assertEquals(BudgetStatus.EXCEEDED, statusFor(101))
    }

    @Test
    fun estado_noRedondeaHaciaElUmbral() {
        // 799 de 1000 es 79,9 %: todavía dentro.
        assertEquals(BudgetStatus.WITHIN, statusFor(799, limit = 1000))
    }

    @Test
    fun estado_conMontosGrandes_noSeDesborda() {
        assertEquals(BudgetStatus.NEAR, statusFor(90_000_000_000_000_000, limit = 100_000_000_000_000_000))
    }

    @Test
    fun ejemploDeLaSpec_resumenYCategoriaLibre() {
        val result = overview(
            budgets = listOf(budget("food", 200_000), budget("transport", 100_000)),
            movements = listOf(movement("food", 170_000), movement("transport", 40_000), movement("health", 90_000)),
            categories = listOf(category("food"), category("transport"), category("health")),
        )

        assertEquals(clp(300_000), result.summary.budgeted)
        assertEquals(clp(210_000), result.summary.spent)
        assertEquals(clp(90_000), result.summary.remaining)
        assertEquals(clp(90_000), result.summary.unbudgeted)
        assertEquals(clp(300_000), result.summary.total)
        assertEquals(listOf(BudgetStatus.NEAR, BudgetStatus.WITHIN), result.rows.map { it.status })
        assertEquals(listOf("health" to clp(90_000)), result.unbudgeted.map { it.category.id to it.spent })
    }

    @Test
    fun filas_enElOrdenDeLasCategorias_conRestanteNegativoYBarraLlena() {
        val result = overview(
            budgets = listOf(budget("b", 1_000), budget("a", 100)),
            movements = listOf(movement("a", 90), movement("a", 40), movement("b", 250)),
            categories = listOf(category("a"), category("b")),
        )

        assertEquals(listOf("a", "b"), result.rows.map { it.category.id })
        assertEquals(clp(130), result.rows[0].spent)
        assertEquals(clp(-30), result.rows[0].remaining)
        assertEquals(0, result.rows[0].progress.compareTo(BigDecimal.ONE))
        assertEquals(0, result.rows[1].progress.compareTo(BigDecimal("0.25")))
    }

    @Test
    fun sinPresupuestos_todoElGastoQuedaSinPresupuesto_ySinGastoNoAparece() {
        val result = overview(emptyList(), listOf(movement("a", 50)), listOf(category("a"), category("b")))

        assertTrue(result.rows.isEmpty())
        assertEquals(listOf("a"), result.unbudgeted.map { it.category.id })
        assertEquals(clp(0), result.summary.budgeted)
        assertEquals(clp(50), result.summary.total)
    }

    @Test
    fun categoriaArchivada_conservaSuPresupuestoYSuGastoLibre() {
        val result = overview(
            budgets = listOf(budget("a", 100)),
            movements = listOf(movement("b", 20)),
            categories = listOf(
                category("a", status = CategoryStatus.DEPRECATED),
                category("b", status = CategoryStatus.DEPRECATED),
            ),
        )

        assertTrue(result.rows.single().isArchived)
        assertTrue(result.unbudgeted.single().isArchived)
    }

    @Test
    fun losIngresosNoCuentan_yLaPosicionDeColorEsEntreLasDeGasto() {
        val result = overview(
            budgets = listOf(budget("b", 100)),
            movements = listOf(movement("salary", 5_000, MovementType.INCOME), movement("b", 10)),
            categories = listOf(category("salary", CategoryType.INCOME), category("a"), category("b")),
        )

        assertEquals(clp(10), result.summary.total)
        assertEquals(1, result.rows.single().colorPosition)
        assertTrue(result.unbudgeted.isEmpty())
    }

    @Test
    fun categoriaDesconocida_suPresupuestoSeIgnora_ySuGastoCuentaSinFila() {
        val result = overview(
            budgets = listOf(budget("gone", 500)),
            movements = listOf(movement("new", 70)),
            categories = listOf(category("a")),
        )

        assertTrue(result.rows.isEmpty())
        assertTrue(result.unbudgeted.isEmpty())
        assertEquals(clp(0), result.summary.budgeted)
        assertEquals(clp(70), result.summary.unbudgeted)
        assertEquals(clp(70), result.summary.total)
    }

    @Test
    fun monedasDistintasEntreGastosYPresupuestos_noSeSuman() {
        val result = BudgetCalculator.overview(
            listOf(budget("a", 100, currency = "USD")),
            listOf(movement("a", 10)),
            listOf(category("a")),
            "CLP",
        )

        assertEquals(BudgetOverviewResult.MixedCurrencies, result)
    }

    @Test
    fun mesPasadoEnLaMonedaAnterior_seMuestraEnSuMoneda() {
        val result = overview(listOf(budget("a", 100, currency = "USD")), emptyList(), listOf(category("a")))

        assertEquals(Money(100, "USD"), result.summary.budgeted)
    }

    @Test
    fun mesVacio_usaLaMonedaDeLaFamilia_ySinEllaNoSeCalcula() {
        assertEquals(clp(0), overview(emptyList(), emptyList(), emptyList()).summary.total)
        assertEquals(
            BudgetOverviewResult.UnknownCurrency,
            BudgetCalculator.overview(emptyList(), emptyList(), emptyList(), null),
        )
    }

    @Test
    fun transferencia_cuentaEnElPresupuestoDeSuCategoria() {
        val out = movement("a", 60).copy(transfer = TransferLink("tr", TransferDirection.OUT, "Casa", "f-2", linked = true, canManage = true))
        val row = overview(listOf(budget("a", 100)), listOf(movement("a", 30), out), listOf(category("a"))).rows.single()
        assertEquals(clp(90), row.spent)
        assertEquals(BudgetStatus.NEAR, row.status)
    }
}
