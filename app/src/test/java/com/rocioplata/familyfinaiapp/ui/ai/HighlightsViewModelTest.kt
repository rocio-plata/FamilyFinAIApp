package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.assistant.Highlight
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class HighlightsViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Reloj que el test puede adelantar: hoy empieza el 12 de diciembre de 2026. */
    private class MovableClock(var now: Instant = Instant.parse("2026-12-12T15:00:00Z")) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = now
    }

    private class FakeBudgets : BudgetsRepository {
        val data = mutableMapOf<YearMonth, MutableStateFlow<BudgetsData>>()
        val refreshed = mutableListOf<YearMonth>()

        fun flowOf(month: YearMonth) = data.getOrPut(month) { MutableStateFlow(BudgetsData()) }

        override fun budgets(familyId: String, month: YearMonth): Flow<BudgetsData> = flowOf(month)
        override suspend fun refresh(familyId: String, month: YearMonth): BudgetResult<Unit> {
            refreshed += month
            return BudgetResult.Success(Unit)
        }
        override suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> = error("No se usa")
        override suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget> = error("No se usa")
        override suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit> = error("No se usa")
        override suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> = error("No se usa")
        override suspend fun clear() = Unit
        override suspend fun retainFamilies(familyIds: Set<String>) = Unit
    }

    private val dec = YearMonth.of(2026, 12)
    private val nov = YearMonth.of(2026, 11)
    private val jan = YearMonth.of(2027, 1)
    private val food = Category("c-food", CategoryType.EXPENSE, "Comida", null, CategoryStatus.ACTIVE, emptyList())

    private fun expense(id: String, amount: Long, month: YearMonth, day: Int = 2) = Movement(
        id = id, type = MovementType.EXPENSE, amount = Money(amount, "CLP"), categoryId = "c-food", tagId = null,
        paymentMethodId = "p-1", title = "Mov $id", note = null, date = month.atDay(day), recordedBy = "u-1",
        createdAt = Instant.EPOCH,
    )

    private class Rig(
        val vm: HighlightsViewModel,
        val movements: FakeMovements,
        val categories: FakeCategories,
        val budgets: FakeBudgets,
        val connectivity: FakeConnectivity,
        val clock: MovableClock,
        val insufficientRole: () -> Int,
    ) {
        val state get() = vm.uiState.value
    }

    private fun TestScope.create(configure: (FakeMovements, FakeBudgets) -> Unit = { _, _ -> }): Rig {
        val movements = FakeMovements()
        val categories = FakeCategories().apply { data.value = CategoriesData(listOf(food)) }
        val budgets = FakeBudgets()
        configure(movements, budgets)
        val connectivity = FakeConnectivity()
        val clock = MovableClock()
        var insufficient = 0
        val vm = HighlightsViewModel(
            movements, categories, budgets, "f-1", "CLP", MovementDates(clock), connectivity,
            onInsufficientRole = { insufficient++ }, calculationDispatcher = dispatcher,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return Rig(vm, movements, categories, budgets, connectivity, clock) { insufficient }
    }

    @Test
    fun alAbrir_calculaConLosDatosLocales_yRefrescaLosDosMesesPresupuestosYCategorias() = runTest {
        val rig = create { movements, _ ->
            movements.flowOf(dec).value = MovementsData(listOf(expense("d-1", 50_000, dec)))
            movements.flowOf(nov).value = MovementsData(emptyList())
        }

        val content = rig.state as HighlightsUiState.Content
        assertEquals(false, content.isStale)
        assertTrue(content.items.first() is Highlight.MonthTotals)
        assertTrue(content.items.last() is Highlight.LargestExpense)
        assertEquals(setOf(dec, nov), rig.movements.refreshed.toSet())
        assertEquals(listOf(dec), rig.budgets.refreshed)
        assertEquals(1, rig.categories.refreshes)
    }

    @Test
    fun sinConexion_conCopiaLocal_muestraLosHallazgosAunqueFalleElRefresco() = runTest {
        val rig = create { movements, _ ->
            movements.flowOf(dec).value = MovementsData(listOf(expense("d-1", 50_000, dec)), isStale = true)
            movements.onRefresh = { MovementResult.Failure(MovementFailure.Offline) }
        }

        val content = rig.state as HighlightsUiState.Content
        assertEquals(true, content.isStale)
        assertTrue(content.items.isNotEmpty())
    }

    @Test
    fun mesSinMovimientos_estaVacio() = runTest {
        val rig = create { movements, _ -> movements.flowOf(dec).value = MovementsData(emptyList()) }

        assertEquals(HighlightsUiState.Empty(isStale = false), rig.state)
    }

    @Test
    fun sinDatos_cargando_yNoDisponibleSiLaDescargaFalla() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = create { movements, _ ->
            movements.gate = gate
            movements.onRefresh = { MovementResult.Failure(MovementFailure.Network) }
        }
        assertEquals(HighlightsUiState.Loading, rig.state)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(HighlightsUiState.Unavailable, rig.state)
    }

    @Test
    fun losCambiosDeLosRepositoriosSeReflejanSinRecargar() = runTest {
        val rig = create { movements, _ -> movements.flowOf(dec).value = MovementsData(emptyList()) }

        rig.movements.flowOf(dec).value = MovementsData(listOf(expense("d-1", 80_000, dec)))
        rig.budgets.flowOf(dec).value = BudgetsData(listOf(Budget("b-1", "c-food", dec, Money(50_000, "CLP"))))
        advanceUntilIdle()

        val items = (rig.state as HighlightsUiState.Content).items
        assertTrue(items.first() is Highlight.BudgetExceeded)
    }

    @Test
    fun onStart_conOtroMes_usaElMesNuevoYLoRefresca() = runTest {
        val rig = create { movements, _ ->
            movements.flowOf(dec).value = MovementsData(listOf(expense("d-1", 50_000, dec)))
            movements.flowOf(jan).value = MovementsData(emptyList())
        }
        rig.movements.refreshed.clear()

        rig.clock.now = Instant.parse("2027-01-02T10:00:00Z")
        rig.vm.onStart()
        advanceUntilIdle()

        assertEquals(HighlightsUiState.Empty(isStale = false), rig.state)
        assertEquals(setOf(jan, dec), rig.movements.refreshed.toSet())
        assertTrue(jan in rig.budgets.refreshed)
    }

    @Test
    fun alRecuperarLaConexion_refresca() = runTest {
        val rig = create { movements, _ -> movements.flowOf(dec).value = MovementsData(emptyList()) }
        rig.connectivity.flow.emit(false)
        advanceUntilIdle()
        rig.movements.refreshed.clear()

        rig.connectivity.flow.emit(true)
        advanceUntilIdle()

        assertEquals(setOf(dec, nov), rig.movements.refreshed.toSet())
    }

    @Test
    fun sinPermisoEnLaFamilia_avisa() = runTest {
        val rig = create { movements, _ -> movements.onRefresh = { MovementResult.Failure(MovementFailure.NotAllowed) } }

        assertTrue(rig.insufficientRole() >= 1)
    }
}
