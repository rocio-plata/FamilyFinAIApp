package com.rocioplata.familyfinaiapp.ui.budgets

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetStatus
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.ui.movements.FakeCategories
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
import com.rocioplata.familyfinaiapp.ui.movements.FakeMovements
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Reloj que el test puede adelantar. Empieza el 16 de diciembre de 2026. */
    private class MutableClock(var now: Instant = Instant.parse("2026-12-16T15:00:00Z")) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }

    private class FakeBudgets : BudgetsRepository {
        val data = mutableMapOf<YearMonth, MutableStateFlow<BudgetsData>>()
        val refreshed = mutableListOf<YearMonth>()
        var gate: CompletableDeferred<Unit>? = null
        var failure: BudgetFailure? = null

        fun flowOf(month: YearMonth) = data.getOrPut(month) { MutableStateFlow(BudgetsData()) }

        override fun budgets(familyId: String, month: YearMonth): Flow<BudgetsData> = flowOf(month)
        override suspend fun refresh(familyId: String, month: YearMonth): BudgetResult<Unit> {
            refreshed += month
            gate?.await()
            return failure?.let { BudgetResult.Failure(it) } ?: BudgetResult.Success(Unit)
        }
        override suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> = error("No se usa")
        override suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget> =
            error("No se usa")
        override suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit> = error("No se usa")
        override suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> =
            error("No se usa")
        override suspend fun clear() = Unit
        override suspend fun retainFamilies(familyIds: Set<String>) = Unit
    }

    private val clock = MutableClock()
    private val dec = YearMonth.of(2026, 12)
    private val nov = YearMonth.of(2026, 11)
    private val jan = YearMonth.of(2027, 1)

    private fun category(id: String, type: CategoryType = CategoryType.EXPENSE, status: CategoryStatus = CategoryStatus.ACTIVE) =
        Category(id, type, "Cat $id", null, status, emptyList())

    private val food = category("c-food")
    private val fun_ = category("c-fun")
    private val salary = category("c-salary", CategoryType.INCOME)

    private fun budget(month: YearMonth = dec, amount: Long = 200_000, currency: String = "CLP") =
        Budget("b-$month", "c-food", month, Money(amount, currency))

    private fun expense(id: String, amount: Long, categoryId: String = "c-food", month: YearMonth = dec) = Movement(
        id = id, type = MovementType.EXPENSE, amount = Money(amount, "CLP"), categoryId = categoryId, tagId = null,
        paymentMethodId = "m-1", title = id, note = null, date = month.atDay(3), recordedBy = "u-1",
        createdAt = Instant.EPOCH,
    )

    private class Rig(
        val budgets: FakeBudgets,
        val movements: FakeMovements,
        val categories: FakeCategories,
        val connectivity: FakeConnectivity,
        val vm: BudgetsViewModel,
        val insufficientRole: () -> Int,
    ) {
        val state get() = vm.uiState.value
        val content get() = state.content as BudgetsContentState.Content
    }

    private fun TestScope.create(
        currency: String? = "CLP",
        configure: (FakeBudgets, FakeMovements, FakeCategories) -> Unit = { _, _, _ -> },
    ): Rig {
        val budgets = FakeBudgets()
        val movements = FakeMovements()
        val categories = FakeCategories()
        categories.data.value = CategoriesData(listOf(food, fun_, salary))
        budgets.flowOf(dec).value = BudgetsData(listOf(budget()))
        budgets.flowOf(nov).value = BudgetsData(listOf(budget(nov)))
        movements.flowOf(dec).value = MovementsData(listOf(expense("e-1", 170_000), expense("e-2", 9_000, "c-fun")))
        movements.flowOf(nov).value = MovementsData(emptyList())
        configure(budgets, movements, categories)
        val connectivity = FakeConnectivity()
        var rejections = 0
        val vm = BudgetsViewModel(
            budgets, movements, categories, "f-1", currency, MovementDates(clock), connectivity,
        ) { rejections++ }
        vm.uiState.launchIn(backgroundScope)
        advanceUntilIdle()
        return Rig(budgets, movements, categories, connectivity, vm) { rejections }
    }

    @Test
    fun abreEnElMesEnCursoConSusPresupuestosGastoYResumen() = runTest {
        val rig = create()

        assertEquals(dec, rig.state.month)
        assertTrue(rig.state.isCurrentMonth)
        assertTrue(rig.state.canGoNext)
        assertFalse(rig.state.isPast)
        val row = rig.content.overview.rows.single()
        assertEquals(Money(170_000, "CLP"), row.spent)
        assertEquals(BudgetStatus.NEAR, row.status)
        assertEquals("c-fun", rig.content.overview.unbudgeted.single().category.id)
        assertEquals(Money(179_000, "CLP"), rig.content.overview.summary.total)
        assertTrue(rig.content.canEdit)
        assertFalse(rig.content.canCopyPrevious)
        assertFalse(rig.content.isRefreshing)
        // Presupuestos del mes y del anterior, movimientos del mes y categorías.
        assertEquals(setOf(dec, nov), rig.budgets.refreshed.toSet())
        assertEquals(listOf(dec), rig.movements.refreshed)
        assertEquals(1, rig.categories.refreshes)
    }

    @Test
    fun sinDatos_cargaMientrasSeRefrescaYErrorSiFalla() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = create { budgets, _, _ ->
            budgets.flowOf(dec).value = BudgetsData()
            budgets.gate = gate
            budgets.failure = BudgetFailure.Network
        }

        assertEquals(BudgetsContentState.Loading, rig.state.content)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(BudgetsContentState.Error, rig.state.content)
    }

    @Test
    fun reintentar_vuelveACargar() = runTest {
        val rig = create { budgets, _, _ ->
            budgets.flowOf(dec).value = BudgetsData()
            budgets.failure = BudgetFailure.Network
        }
        val gate = CompletableDeferred<Unit>()
        rig.budgets.gate = gate
        rig.budgets.failure = null

        rig.vm.retry()
        advanceUntilIdle()
        assertEquals(BudgetsContentState.Loading, rig.state.content)
        rig.budgets.flowOf(dec).value = BudgetsData(emptyList())
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(rig.content.overview.rows.isEmpty())
    }

    @Test
    fun conCopiaYRefrescoFallido_seConservaLoVisible() = runTest {
        val rig = create { budgets, _, _ ->
            budgets.flowOf(dec).value = BudgetsData(listOf(budget()), isStale = true)
            budgets.failure = BudgetFailure.Network
        }

        assertEquals(1, rig.content.overview.rows.size)
        assertTrue(rig.content.isStale)
    }

    @Test
    fun sinCategorias_errorSiSuRefrescoFalla() = runTest {
        val rig = create { _, _, categories ->
            categories.data.value = CategoriesData()
            categories.refreshFails = true
        }

        assertEquals(BudgetsContentState.Error, rig.state.content)
    }

    @Test
    fun mesVacioConAnteriorConPresupuestos_permiteCopiar() = runTest {
        val rig = create { budgets, _, _ -> budgets.flowOf(dec).value = BudgetsData(emptyList()) }

        assertTrue(rig.content.canCopyPrevious)

        rig.budgets.flowOf(nov).value = BudgetsData(emptyList())
        advanceUntilIdle()

        assertFalse(rig.content.canCopyPrevious)
    }

    @Test
    fun mesPasado_esSoloConsulta() = runTest {
        val rig = create { _, _, _ -> }
        rig.budgets.flowOf(nov).value = BudgetsData(emptyList())
        rig.budgets.flowOf(nov.minusMonths(1)).value = BudgetsData(listOf(budget(nov.minusMonths(1))))
        rig.budgets.refreshed.clear()

        rig.vm.previousMonth()
        advanceUntilIdle()

        assertEquals(nov, rig.state.month)
        assertTrue(rig.state.isPast)
        assertFalse(rig.content.canEdit)
        assertFalse(rig.content.canCopyPrevious)
        // No se pide el anterior de un mes que no se puede editar.
        assertEquals(listOf(nov), rig.budgets.refreshed)
    }

    @Test
    fun navegaHastaDoceMesesAdelanteYVuelveAlActual() = runTest {
        val rig = create()

        repeat(15) { rig.vm.nextMonth() }
        advanceUntilIdle()

        assertEquals(dec.plusMonths(12), rig.state.month)
        assertFalse(rig.state.canGoNext)

        rig.vm.goToCurrentMonth()
        advanceUntilIdle()

        assertEquals(dec, rig.state.month)
        assertTrue(rig.state.isCurrentMonth)
    }

    @Test
    fun registrarEditarOEliminarUnGasto_actualizaLoGastado() = runTest {
        val rig = create()

        rig.movements.flowOf(dec).value = MovementsData(listOf(expense("e-1", 200_001)))
        advanceUntilIdle()
        assertEquals(BudgetStatus.EXCEEDED, rig.content.overview.rows.single().status)

        rig.movements.flowOf(dec).value = MovementsData(emptyList())
        advanceUntilIdle()
        assertEquals(Money.zero("CLP"), rig.content.overview.rows.single().spent)
    }

    @Test
    fun sinMonedaDeLaFamilia_seConsultaSinPoderCambiar() = runTest {
        val rig = create(currency = null)

        assertFalse(rig.content.canEdit)
        assertEquals(1, rig.content.overview.rows.size)
    }

    @Test
    fun monedasMezcladas_error() = runTest {
        val rig = create { budgets, _, _ -> budgets.flowOf(dec).value = BudgetsData(listOf(budget(currency = "USD"))) }

        assertEquals(BudgetsContentState.Error, rig.state.content)
    }

    @Test
    fun alCambiarElMesEnCurso_elQueSeVePasaASoloConsulta() = runTest {
        val rig = create()
        clock.now = Instant.parse("2027-01-02T10:00:00Z")

        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(dec, rig.state.month)
        assertTrue(rig.state.isPast)
        assertFalse(rig.state.isCurrentMonth)
        assertFalse(rig.content.canEdit)

        rig.budgets.flowOf(jan).value = BudgetsData(emptyList())
        rig.movements.flowOf(jan).value = MovementsData(emptyList())
        rig.vm.goToCurrentMonth()
        advanceUntilIdle()

        assertEquals(jan, rig.state.month)
        assertTrue(rig.content.canCopyPrevious)
    }

    @Test
    fun alRecuperarLaConexion_seRefresca() = runTest {
        val rig = create()
        rig.connectivity.flow.emit(true)
        advanceUntilIdle()
        val before = rig.movements.refreshed.size

        rig.connectivity.flow.emit(false)
        rig.connectivity.flow.emit(true)
        advanceUntilIdle()

        assertEquals(before + 1, rig.movements.refreshed.size)
    }

    @Test
    fun rechazoPorPertenencia_avisaALaPantalla() = runTest {
        val rig = create { budgets, _, _ -> budgets.failure = BudgetFailure.NotAllowed }

        assertEquals(1, rig.insufficientRole())
    }

    @Test
    fun rechazoDeLosMovimientos_tambienAvisa() = runTest {
        val rig = create { _, movements, _ ->
            movements.onRefresh = { MovementResult.Failure(MovementFailure.NotAllowed) }
        }

        assertEquals(1, rig.insufficientRole())
    }

    @Test
    fun sinCategoriasDeGastoActivas_seIndica() = runTest {
        val rig = create { budgets, _, categories ->
            budgets.flowOf(dec).value = BudgetsData(emptyList())
            categories.data.value = CategoriesData(listOf(category("c-old", status = CategoryStatus.DEPRECATED), salary))
        }

        assertFalse(rig.content.hasActiveExpenseCategories)
    }
}
