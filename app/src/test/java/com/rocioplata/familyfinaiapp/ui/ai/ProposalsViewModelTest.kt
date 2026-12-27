package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.movements.TransferLink
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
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
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.ui.movements.FakeCategories
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
import com.rocioplata.familyfinaiapp.ui.movements.FakeMovements
import com.rocioplata.familyfinaiapp.ui.proposals.FakeBudgets
import com.rocioplata.familyfinaiapp.ui.proposals.FakeDismissals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class ProposalsViewModelTest {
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

    private val dec = YearMonth.of(2026, 12)
    private val nov = YearMonth.of(2026, 11)
    private val oct = YearMonth.of(2026, 10)
    private val sep = YearMonth.of(2026, 9)
    private val aug = YearMonth.of(2026, 8)
    private val jan = YearMonth.of(2027, 1)
    private val subs = Category("c-subs", CategoryType.EXPENSE, "Suscripciones", null, CategoryStatus.ACTIVE, emptyList())
    private val netflixKey = "recurring|netflix|c-subs|2026-12"

    private fun netflix(month: YearMonth, id: String = "n-$month") = Movement(
        id = id, type = MovementType.EXPENSE, amount = Money(9_990, "CLP"), categoryId = "c-subs", tagId = null,
        paymentMethodId = "p-1", title = "Netflix", note = null, date = month.atDay(5), recordedBy = "u-1",
        createdAt = Instant.EPOCH,
    )

    private class Rig(
        val vm: ProposalsViewModel,
        val movements: FakeMovements,
        val budgets: FakeBudgets,
        val dismissals: FakeDismissals,
        val connectivity: FakeConnectivity,
        val clock: MovableClock,
        val insufficientRole: () -> Int,
    ) {
        val state get() = vm.uiState.value
    }

    /** Sin configurar nada, los 4 meses tienen el recurrente «Netflix» en los 3 anteriores y no este mes. */
    private fun FakeMovements.withRecurring(months: List<YearMonth> = listOf(sep, oct, nov), current: YearMonth = dec) {
        flowOf(current).value = MovementsData(emptyList())
        months.forEach { flowOf(it).value = MovementsData(listOf(netflix(it))) }
    }

    private fun TestScope.create(configure: (FakeMovements, FakeBudgets) -> Unit = { m, _ -> m.withRecurring() }): Rig {
        val movements = FakeMovements()
        val categories = FakeCategories().apply { data.value = CategoriesData(listOf(subs)) }
        val budgets = FakeBudgets()
        val dismissals = FakeDismissals()
        configure(movements, budgets)
        val connectivity = FakeConnectivity()
        val clock = MovableClock()
        var insufficient = 0
        val vm = ProposalsViewModel(
            movements, categories, budgets, dismissals, "f-1", "CLP", MovementDates(clock), connectivity,
            onInsufficientRole = { insufficient++ }, calculationDispatcher = dispatcher,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return Rig(vm, movements, budgets, dismissals, connectivity, clock) { insufficient }
    }

    @Test
    fun alAbrir_calculaConLaCopiaYRefrescaCuatroMesesPresupuestosYCategorias() = runTest {
        val rig = create()

        val content = rig.state as ProposalsUiState.Content
        assertEquals(listOf(netflixKey), content.items.map { it.key })
        assertEquals(false, content.isStale)
        assertEquals(setOf(dec, nov, oct, sep), rig.movements.refreshed.toSet())
        assertEquals(setOf(dec, jan), rig.budgets.refreshed.toSet())
    }

    @Test
    fun sinConexion_conCopiaVieja_muestraLasPropuestas() = runTest {
        val rig = create { movements, _ ->
            movements.withRecurring()
            movements.flowOf(oct).value = MovementsData(listOf(netflix(oct)), isStale = true)
            movements.onRefresh = { MovementResult.Failure(MovementFailure.Offline) }
        }

        val content = rig.state as ProposalsUiState.Content
        assertEquals(true, content.isStale)
        assertEquals(1, content.items.size)
    }

    @Test
    fun sinPropuestas_vacio() = runTest {
        val rig = create { movements, _ -> listOf(dec, nov, oct, sep).forEach { movements.flowOf(it).value = MovementsData(emptyList()) } }

        assertEquals(ProposalsUiState.Empty(isStale = false), rig.state)
    }

    @Test
    fun faltaUnMes_cargandoYNoDisponibleSiSuDescargaFalla() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = create { movements, _ ->
            listOf(dec, nov, oct).forEach { movements.flowOf(it).value = MovementsData(emptyList()) }
            movements.gate = gate
            movements.onRefresh = { month -> if (month == sep) MovementResult.Failure(MovementFailure.Network) else MovementResult.Success(Unit) }
        }
        assertEquals(ProposalsUiState.Loading, rig.state)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(ProposalsUiState.Unavailable, rig.state)
    }

    @Test
    fun descartar_quitaLaTarjetaYLaRecuerda() = runTest {
        val rig = create()

        rig.vm.dismiss(netflixKey)
        advanceUntilIdle()

        assertEquals(setOf(netflixKey), rig.dismissals.keys.value)
        assertEquals(ProposalsUiState.Empty(isStale = false), rig.state)
    }

    @Test
    fun alRegistrarseElRecurrente_laPropuestaDesaparece() = runTest {
        val rig = create()

        rig.movements.flowOf(dec).value = MovementsData(listOf(netflix(dec)))
        advanceUntilIdle()

        assertEquals(ProposalsUiState.Empty(isStale = false), rig.state)
    }

    @Test
    fun presupuestos_mesVacioProponeYAlCrearseDesaparece() = runTest {
        val rig = create { movements, budgets ->
            movements.withRecurring()
            budgets.flowOf(dec).value = BudgetsData(emptyList())
        }
        assertTrue((rig.state as ProposalsUiState.Content).items.any { it is Proposal.BudgetPlan })

        rig.budgets.flowOf(dec).value = BudgetsData(listOf(Budget("b-1", "c-subs", dec, Money(10_000, "CLP"))))
        advanceUntilIdle()

        assertTrue((rig.state as ProposalsUiState.Content).items.none { it is Proposal.BudgetPlan })
    }

    @Test
    fun onStart_otroMes_usaLosMesesNuevos() = runTest {
        val rig = create { movements, _ ->
            movements.withRecurring()
            movements.flowOf(jan).value = MovementsData(emptyList())
        }
        rig.movements.refreshed.clear()

        rig.clock.now = Instant.parse("2027-01-12T10:00:00Z")
        rig.vm.onStart()
        advanceUntilIdle()

        // Enero: los anteriores son diciembre (sin Netflix), noviembre y octubre, así que ya no es recurrente.
        assertEquals(ProposalsUiState.Empty(isStale = false), rig.state)
        assertEquals(setOf(jan, dec, nov, oct), rig.movements.refreshed.toSet())
        assertTrue(YearMonth.of(2027, 2) in rig.budgets.refreshed)
    }

    @Test
    fun descargaComoMucho3MesesALaVez() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = create { movements, _ ->
            movements.withRecurring()
            movements.gate = gate
        }
        assertEquals(3, rig.movements.refreshed.size)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(4, rig.movements.refreshed.size)
    }

    @Test
    fun alRecuperarLaConexion_refresca() = runTest {
        val rig = create()
        rig.connectivity.flow.emit(false)
        advanceUntilIdle()
        rig.movements.refreshed.clear()

        rig.connectivity.flow.emit(true)
        advanceUntilIdle()

        assertEquals(setOf(dec, nov, oct, sep), rig.movements.refreshed.toSet())
    }

    @Test
    fun sinPermisoEnLaFamilia_avisa() = runTest {
        val rig = create { movements, _ -> movements.onRefresh = { MovementResult.Failure(MovementFailure.NotAllowed) } }

        assertTrue(rig.insufficientRole() >= 1)
    }

    @Test
    fun noUsaElMesDeHaceCuatro() = runTest {
        val rig = create()

        assertTrue(aug !in rig.movements.refreshed)
    }

    @Test
    fun transferenciaFrecuente_desapareceAlRegistrarlaODescartarla() = runTest {
        fun transfer(month: YearMonth) = netflix(month).copy(
            transfer = TransferLink("tr-$month", TransferDirection.OUT, "Casa", "f-2", linked = true, canManage = true),
        )
        val withTransfers: (FakeMovements, FakeBudgets) -> Unit = { movements, _ ->
            movements.withRecurring()
            listOf(sep, oct, nov).forEach { movements.flowOf(it).value = MovementsData(listOf(transfer(it))) }
        }
        val key = "transfer|netflix|f-2|2026-12"

        val registered = create(withTransfers)
        assertEquals(listOf(key), (registered.state as ProposalsUiState.Content).items.map { it.key })
        registered.movements.flowOf(dec).value = MovementsData(listOf(transfer(dec)))
        advanceUntilIdle()
        assertEquals(ProposalsUiState.Empty(isStale = false), registered.state)

        val dismissed = create(withTransfers)
        dismissed.vm.dismiss(key)
        advanceUntilIdle()
        assertEquals(ProposalsUiState.Empty(isStale = false), dismissed.state)
    }
}
