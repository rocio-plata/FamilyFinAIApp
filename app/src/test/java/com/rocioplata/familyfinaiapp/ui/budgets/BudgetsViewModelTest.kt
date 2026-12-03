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
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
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
import kotlinx.coroutines.flow.update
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
        /** Llamadas de cambio recibidas, en orden. */
        val calls = mutableListOf<String>()
        var changeGate: CompletableDeferred<Unit>? = null
        var changeFailure: BudgetFailure? = null

        override suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> {
            val created = Budget("b-new", budget.categoryId, budget.month, budget.limit)
            return change("create ${budget.categoryId} ${budget.month} ${budget.limit.amountMinor}", created) {
                it + created
            }
        }

        override suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget> {
            val changed = budget.copy(limit = limit)
            return change("change ${budget.id} ${limit.amountMinor}", changed) { list ->
                list.map { if (it.id == budget.id) changed else it }
            }
        }

        override suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit> {
            val month = budget.month
            calls += "delete ${budget.id}"
            changeGate?.await()
            changeFailure?.let { return BudgetResult.Failure(it) }
            flowOf(month).update { data -> data.copy(budgets = data.budgets?.filterNot { it.id == budget.id }) }
            return BudgetResult.Success(Unit)
        }

        private suspend fun change(
            call: String,
            result: Budget,
            apply: (List<Budget>) -> List<Budget>,
        ): BudgetResult<Budget> {
            calls += call
            changeGate?.await()
            changeFailure?.let { return BudgetResult.Failure(it) }
            flowOf(result.month).update { data -> data.copy(budgets = data.budgets?.let(apply)) }
            return BudgetResult.Success(result)
        }

        var omittedOnCopy = 0

        override suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> {
            calls += "copy $month"
            changeGate?.await()
            changeFailure?.let { return BudgetResult.Failure(it) }
            val copied = flowOf(month.minusMonths(1)).value.budgets.orEmpty().drop(omittedOnCopy)
                .map { it.copy(id = "copy-${it.id}", month = month) }
            flowOf(month).update { it.copy(budgets = copied) }
            return BudgetResult.Success(BudgetsCopy(copied, omittedOnCopy))
        }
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
        val currencyMismatches: () -> Int,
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
        var mismatches = 0
        val vm = BudgetsViewModel(
            budgets, movements, categories, "f-1", currency, MovementDates(clock), connectivity,
            onInsufficientRole = { rejections++ },
            onCurrencyMismatch = { mismatches++ },
        )
        vm.uiState.launchIn(backgroundScope)
        advanceUntilIdle()
        return Rig(budgets, movements, categories, connectivity, vm, { rejections }, { mismatches })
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

    // Formulario y operaciones (RF-02, RF-03, RF-05)

    private val Rig.form get() = checkNotNull(state.form).form

    private fun TestScope.openCreateFilled(rig: Rig, categoryId: String = "c-fun", amount: String = "50000") {
        rig.vm.openCreate()
        rig.vm.onCategorySelected(categoryId)
        rig.vm.onAmountChange(amount)
        advanceUntilIdle()
    }

    private fun TestScope.openChange(rig: Rig, amount: String? = null) {
        rig.vm.openChange(rig.content.overview.rows.single().budget)
        amount?.let(rig.vm::onAmountChange)
        advanceUntilIdle()
    }

    private fun TestScope.save(rig: Rig) {
        rig.vm.save()
        advanceUntilIdle()
    }

    @Test
    fun crear_soloOfreceCategoriasDeGastoActivasSinPresupuestoEnElMes() = runTest {
        val rig = create { _, _, categories ->
            categories.data.value = CategoriesData(
                listOf(food, fun_, category("c-old", status = CategoryStatus.DEPRECATED), salary),
            )
        }

        rig.vm.openCreate()
        advanceUntilIdle()

        assertEquals(listOf("c-fun"), rig.state.form!!.options.map { it.category.id })
        assertEquals(1, rig.state.form!!.options.single().colorPosition)
        assertEquals("", rig.form.amountText)
        assertEquals(null, rig.state.form!!.selected)
    }

    @Test
    fun crear_guardaEnElMesElegidoCierraYAparece() = runTest {
        val rig = create { budgets, movements, _ ->
            budgets.flowOf(jan).value = BudgetsData(emptyList())
            movements.flowOf(jan).value = MovementsData(emptyList())
        }
        rig.vm.nextMonth()
        advanceUntilIdle()

        openCreateFilled(rig)
        save(rig)

        assertEquals(listOf("create c-fun 2027-01 50000"), rig.budgets.calls)
        assertEquals(null, rig.state.form)
        assertEquals("c-fun", rig.content.overview.rows.single().category.id)
        assertEquals(listOf("c-food"), rig.content.availableCategories.map { it.category.id })
    }

    @Test
    fun sinCategoriasDisponibles_noSeAbreElAlta() = runTest {
        val rig = create { _, _, categories -> categories.data.value = CategoriesData(listOf(food, salary)) }

        rig.vm.openCreate()
        advanceUntilIdle()

        assertTrue(rig.content.availableCategories.isEmpty())
        assertEquals(null, rig.state.form)
    }

    @Test
    fun validaciones_noEnvianYMarcanElCampo() = runTest {
        val rig = create()
        rig.vm.openCreate()
        save(rig)

        assertTrue(rig.form.categoryMissing)
        assertEquals(AmountError.REQUIRED, rig.form.amountError)

        rig.vm.onCategorySelected("c-fun")
        rig.vm.onAmountChange("0")
        save(rig)

        assertFalse(rig.form.categoryMissing)
        assertEquals(AmountError.MUST_BE_POSITIVE, rig.form.amountError)
        assertTrue(rig.budgets.calls.isEmpty())
    }

    @Test
    fun elMontoEsUnSoloNumeroConLosDecimalesDeLaMoneda() = runTest {
        val rig = create()
        rig.vm.openCreate()

        rig.vm.onAmountChange("1500+200-1,5")
        advanceUntilIdle()
        assertEquals("150020015", rig.form.amountText)

        rig.vm.onAmountChange("9999999999999")
        advanceUntilIdle()
        assertEquals("999999999999", rig.form.amountText)

        val usd = create(currency = "USD") { budgets, movements, _ ->
            budgets.flowOf(dec).value = BudgetsData(emptyList())
            movements.flowOf(dec).value = MovementsData(emptyList())
        }
        openCreateFilled(usd, amount = "12,5")
        save(usd)

        assertEquals(listOf("create c-fun 2026-12 1250"), usd.budgets.calls)
    }

    @Test
    fun cambiar_empiezaConElMontoYActualizaLimiteYEstadoSoloDeEseMes() = runTest {
        val rig = create()
        openChange(rig)
        assertEquals("200000", rig.form.amountText)
        assertEquals("c-food", rig.state.form!!.selected!!.category.id)

        rig.vm.onAmountChange("150000")
        save(rig)

        assertEquals(listOf("change b-2026-12 150000"), rig.budgets.calls)
        assertEquals(null, rig.state.form)
        assertEquals(BudgetStatus.EXCEEDED, rig.content.overview.rows.single().status)
        assertEquals(Money(200_000, "CLP"), rig.budgets.flowOf(nov).value.budgets!!.single().limit)
    }

    @Test
    fun cambiarSinCambios_cierraSinLlamar() = runTest {
        val rig = create()
        openChange(rig)

        save(rig)

        assertEquals(null, rig.state.form)
        assertTrue(rig.budgets.calls.isEmpty())
    }

    @Test
    fun descartar_soloSeConfirmaSiHayCambios() = runTest {
        val rig = create()
        openChange(rig)
        rig.vm.requestCloseForm()
        advanceUntilIdle()
        assertEquals(null, rig.state.form)

        openChange(rig, amount = "1")
        rig.vm.requestCloseForm()
        advanceUntilIdle()
        assertTrue(rig.form.confirmingDiscard)

        rig.vm.dismissDiscard()
        advanceUntilIdle()
        assertEquals("1", rig.form.amountText)
        assertFalse(rig.form.confirmingDiscard)

        rig.vm.requestCloseForm()
        rig.vm.confirmDiscard()
        advanceUntilIdle()
        assertEquals(null, rig.state.form)
        assertTrue(rig.budgets.calls.isEmpty())
    }

    @Test
    fun quitar_pideConfirmacionYQuitaSoloEseMes() = runTest {
        val rig = create()
        openChange(rig)

        rig.vm.confirmRemoval()
        advanceUntilIdle()
        assertTrue(rig.budgets.calls.isEmpty())

        rig.vm.requestRemoval()
        advanceUntilIdle()
        assertTrue(rig.form.confirmingRemoval)
        rig.vm.dismissRemoval()
        advanceUntilIdle()
        assertFalse(rig.form.confirmingRemoval)

        rig.vm.requestRemoval()
        rig.vm.confirmRemoval()
        advanceUntilIdle()

        assertEquals(listOf("delete b-2026-12"), rig.budgets.calls)
        assertEquals(null, rig.state.form)
        assertTrue(rig.content.overview.rows.isEmpty())
        assertEquals(1, rig.budgets.flowOf(nov).value.budgets!!.size)
        // Se puede volver a crear.
        assertTrue("c-food" in rig.content.availableCategories.map { it.category.id })
    }

    @Test
    fun dobleToque_enviaUnaSolaVezYElDialogoNoCambiaMientras() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = create { budgets, _, _ -> budgets.changeGate = gate }
        openCreateFilled(rig)

        rig.vm.save()
        rig.vm.save()
        rig.vm.onAmountChange("1")
        rig.vm.requestCloseForm()
        advanceUntilIdle()

        assertTrue(rig.form.isSaving)
        assertEquals("50000", rig.form.amountText)
        assertFalse(rig.form.confirmingDiscard)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, rig.budgets.calls.size)
        assertEquals(null, rig.state.form)
    }

    @Test
    fun dobleConfirmacionDeQuitar_enviaUnaSolaVez() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = create { budgets, _, _ -> budgets.changeGate = gate }
        openChange(rig)
        rig.vm.requestRemoval()

        rig.vm.confirmRemoval()
        rig.vm.confirmRemoval()
        rig.vm.save()
        advanceUntilIdle()

        assertTrue(rig.form.isRemoving)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("delete b-2026-12"), rig.budgets.calls)
    }

    @Test
    fun sinConexionYOtrosFallos_conservanLoEscritoYPermitenReintentar() = runTest {
        val rig = create()
        openCreateFilled(rig)
        listOf(BudgetFailure.Offline, BudgetFailure.Network, BudgetFailure.InvalidData, BudgetFailure.Unknown)
            .forEach { failure ->
                rig.budgets.changeFailure = failure
                save(rig)

                assertEquals(failure, rig.form.failure)
                assertEquals("50000", rig.form.amountText)
                assertEquals("c-fun", rig.form.categoryId)
                assertFalse(rig.form.isSaving)
            }

        rig.budgets.changeFailure = null
        save(rig)
        assertEquals(null, rig.state.form)
    }

    @Test
    fun quitarSinConexion_dejaElDialogoConElAviso() = runTest {
        val rig = create { budgets, _, _ -> budgets.changeFailure = BudgetFailure.Offline }
        openChange(rig)
        rig.vm.requestRemoval()
        rig.vm.confirmRemoval()
        advanceUntilIdle()

        assertEquals(BudgetFailure.Offline, rig.form.failure)
        assertFalse(rig.form.isRemoving)
        assertFalse(rig.form.confirmingRemoval)
        assertEquals(1, rig.content.overview.rows.size)
    }

    @Test
    fun duplicadoYNoEncontrado_avisanCierranYRefrescan() = runTest {
        listOf(BudgetFailure.Duplicate, BudgetFailure.NotFound).forEach { failure ->
            val rig = create { budgets, _, _ -> budgets.changeFailure = failure }
            openChange(rig, amount = "5")
            rig.budgets.refreshed.clear()

            save(rig)

            assertEquals(null, rig.state.form)
            assertEquals(BudgetsNotice.Failed(failure), rig.state.notice)
            assertEquals(listOf(dec), rig.budgets.refreshed)
            rig.vm.consumeNotice()
            advanceUntilIdle()
            assertEquals(null, rig.state.notice)
        }
    }

    @Test
    fun categoriaArchivadaOBorrada_pideOtraYRefrescaCategorias() = runTest {
        listOf(BudgetFailure.CategoryNotActive, BudgetFailure.CategoryNotFound).forEach { failure ->
            val rig = create { budgets, _, _ -> budgets.changeFailure = failure }
            openCreateFilled(rig)
            val refreshes = rig.categories.refreshes

            save(rig)

            assertEquals(failure, rig.form.failure)
            assertEquals(null, rig.form.categoryId)
            assertEquals("50000", rig.form.amountText)
            assertEquals(refreshes + 1, rig.categories.refreshes)
        }
    }

    @Test
    fun monedaDistinta_avisaYVuelveAConsultarLaCabecera() = runTest {
        val rig = create { budgets, _, _ -> budgets.changeFailure = BudgetFailure.CurrencyMismatch }
        openCreateFilled(rig)

        save(rig)

        assertEquals(BudgetFailure.CurrencyMismatch, rig.form.failure)
        assertEquals(1, rig.currencyMismatches())
        assertEquals(0, rig.insufficientRole())
    }

    @Test
    fun rechazoPorPertenencia_cierraYReevaluaLaFamilia() = runTest {
        val rig = create { budgets, _, _ -> budgets.changeFailure = BudgetFailure.NotAllowed }
        openCreateFilled(rig)

        save(rig)

        assertEquals(null, rig.state.form)
        assertEquals(1, rig.insufficientRole())
    }

    @Test
    fun siElMesPasoASerPasado_noSeEnviaYSeAvisa() = runTest {
        val rig = create()
        openCreateFilled(rig)
        clock.now = Instant.parse("2027-01-01T08:00:00Z")

        save(rig)

        assertTrue(rig.budgets.calls.isEmpty())
        assertEquals(null, rig.state.form)
        assertEquals(BudgetsNotice.MonthIsPast, rig.state.notice)
        assertTrue(rig.state.isPast)
        assertFalse(rig.content.canEdit)
    }

    @Test
    fun siElMesPasoASerPasado_tampocoSeQuita() = runTest {
        val rig = create()
        openChange(rig)
        rig.vm.requestRemoval()
        clock.now = Instant.parse("2027-01-01T08:00:00Z")

        rig.vm.confirmRemoval()
        advanceUntilIdle()

        assertTrue(rig.budgets.calls.isEmpty())
        assertEquals(BudgetsNotice.MonthIsPast, rig.state.notice)
    }

    @Test
    fun mesPasadoOSinMoneda_noAbrenElDialogo() = runTest {
        val past = create()
        past.vm.previousMonth()
        advanceUntilIdle()
        past.vm.openCreate()
        past.vm.openChange(past.content.overview.rows.single().budget)
        advanceUntilIdle()
        assertEquals(null, past.state.form)

        val unknown = create(currency = null)
        unknown.vm.openCreate()
        unknown.vm.openChange(unknown.content.overview.rows.single().budget)
        advanceUntilIdle()
        assertEquals(null, unknown.state.form)
    }

    // Copiar el mes anterior (RF-04)

    /** Diciembre vacío y noviembre con los presupuestos indicados. */
    private fun TestScope.emptyMonth(
        previous: List<Budget> = listOf(budget(nov)),
        configure: (FakeBudgets) -> Unit = {},
    ) = create { budgets, _, _ ->
        budgets.flowOf(dec).value = BudgetsData(emptyList())
        budgets.flowOf(nov).value = BudgetsData(previous)
        configure(budgets)
    }

    private fun TestScope.copy(rig: Rig) {
        rig.vm.copyPreviousMonth()
        advanceUntilIdle()
    }

    @Test
    fun copiar_traeLosDelMesAnteriorSinAvisoYDejaDeOfrecerse() = runTest {
        val rig = emptyMonth()
        assertTrue(rig.content.canCopyPrevious)

        copy(rig)

        assertEquals(listOf("copy 2026-12"), rig.budgets.calls)
        assertEquals(Money(200_000, "CLP"), rig.content.overview.rows.single().budget.limit)
        assertFalse(rig.content.canCopyPrevious)
        assertFalse(rig.state.isCopying)
        assertEquals(null, rig.state.notice)
    }

    @Test
    fun copiar_noSeLlamaSiNoSeOfrece() = runTest {
        val withBudgets = create()
        copy(withBudgets)
        val withoutPrevious = emptyMonth(previous = emptyList())
        assertFalse(withoutPrevious.content.canCopyPrevious)
        copy(withoutPrevious)
        val past = emptyMonth()
        past.vm.previousMonth()
        advanceUntilIdle()
        copy(past)

        assertTrue(withBudgets.budgets.calls.isEmpty())
        assertTrue(withoutPrevious.budgets.calls.isEmpty())
        assertTrue(past.budgets.calls.isEmpty())
    }

    @Test
    fun copiar_avisaDeLasOmitidasTambienSiLoSonTodas() = runTest {
        val some = emptyMonth(
            previous = listOf(budget(nov).copy(id = "b-old", categoryId = "c-old"), budget(nov)),
        ) { it.omittedOnCopy = 1 }
        copy(some)
        assertEquals(BudgetsNotice.CopiedWithOmissions(copied = 1, omitted = 1), some.state.notice)

        val all = emptyMonth { it.omittedOnCopy = 1 }
        copy(all)
        assertEquals(BudgetsNotice.CopiedWithOmissions(copied = 0, omitted = 1), all.state.notice)
        assertTrue(all.content.overview.rows.isEmpty())
    }

    @Test
    fun copiar_unaSolaVezYSinOtrasOperacionesMientras() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = emptyMonth { it.changeGate = gate }

        rig.vm.copyPreviousMonth()
        rig.vm.copyPreviousMonth()
        advanceUntilIdle()
        rig.vm.openCreate()
        advanceUntilIdle()

        assertTrue(rig.state.isCopying)
        assertEquals(null, rig.state.form)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("copy 2026-12"), rig.budgets.calls)
        assertFalse(rig.state.isCopying)
    }

    @Test
    fun copiar_conElDialogoAbiertoSeIgnora() = runTest {
        val rig = emptyMonth()
        rig.vm.openCreate()

        copy(rig)

        assertTrue(rig.budgets.calls.isEmpty())
    }

    @Test
    fun copiar_mesOcupadoOAnteriorVacio_avisaYRefresca() = runTest {
        listOf(BudgetFailure.PeriodNotEmpty, BudgetFailure.NothingToCopy).forEach { failure ->
            val rig = emptyMonth { it.changeFailure = failure }
            rig.budgets.refreshed.clear()

            copy(rig)

            assertEquals(BudgetsNotice.Failed(failure), rig.state.notice)
            assertEquals(setOf(dec, nov), rig.budgets.refreshed.toSet())
            assertFalse(rig.state.isCopying)
        }
    }

    @Test
    fun copiar_otraMoneda_avisaSinTocarLaCabecera() = runTest {
        val rig = emptyMonth { it.changeFailure = BudgetFailure.CurrencyMismatch }

        copy(rig)

        assertEquals(BudgetsNotice.CopyCurrencyMismatch, rig.state.notice)
        assertEquals(0, rig.currencyMismatches())
    }

    @Test
    fun copiar_sinConexionORed_avisaYPermiteReintentar() = runTest {
        val rig = emptyMonth()
        listOf(BudgetFailure.Offline, BudgetFailure.Network).forEach { failure ->
            rig.budgets.changeFailure = failure
            copy(rig)
            assertEquals(BudgetsNotice.Failed(failure), rig.state.notice)
        }
        rig.budgets.changeFailure = null

        copy(rig)

        assertEquals(1, rig.content.overview.rows.size)
        assertEquals(null, rig.state.notice)
    }

    @Test
    fun copiar_rechazoPorPertenencia_reevaluaLaFamilia() = runTest {
        val rig = emptyMonth { it.changeFailure = BudgetFailure.NotAllowed }

        copy(rig)

        assertEquals(1, rig.insufficientRole())
    }

    @Test
    fun copiar_siElMesPasoASerPasado_noSeEnvia() = runTest {
        val rig = emptyMonth()
        clock.now = Instant.parse("2027-01-01T08:00:00Z")

        copy(rig)

        assertTrue(rig.budgets.calls.isEmpty())
        assertEquals(BudgetsNotice.MonthIsPast, rig.state.notice)
        assertFalse(rig.content.canCopyPrevious)
    }
}
