package com.rocioplata.familyfinaiapp.ui.proposals

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.proposals.BudgetPlanItem
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Revisión de una propuesta de presupuestos (T-10 de la 019: RF-10, RF-11, CA-04, CA-06, CA-12). */
@OptIn(ExperimentalCoroutinesApi::class)
class BudgetProposalViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val month = YearMonth.of(2026, 12)
    private fun category(id: String, name: String) = Category(id, CategoryType.EXPENSE, name, null, CategoryStatus.ACTIVE, emptyList())
    private fun clp(amount: Long) = Money(amount, "CLP")
    private val food = category("c-food", "Comida")
    private val home = category("c-home", "Hogar")
    private val fun_ = category("c-fun", "Ocio")
    private val plan = Proposal.BudgetPlan(
        key = "budgets|2026-12", month = month,
        items = listOf(BudgetPlanItem(food, clp(320_000)), BudgetPlanItem(home, clp(150_000)), BudgetPlanItem(fun_, clp(40_000))),
    )

    private class Rig(val budgets: FakeBudgets, val vm: BudgetProposalViewModel, val done: List<Pair<Int, Int>>, val closed: () -> Int, val roles: () -> Int) {
        val state get() = vm.uiState.value
        fun row(id: String) = state.rows.single { it.category.id == id }
    }

    private fun TestScope.open(
        today: String = "2026-12-12T15:00:00Z",
        budgets: FakeBudgets = FakeBudgets(),
        proposal: Proposal.BudgetPlan = plan,
    ): Rig {
        val dates = MovementDates(Clock.fixed(Instant.parse(today), ZoneId.of("UTC")))
        val done = mutableListOf<Pair<Int, Int>>()
        var closed = 0
        var roles = 0
        val vm = BudgetProposalViewModel(
            budgets, "f-1", proposal, "CLP", dates,
            onDone = { c, s -> done += c to s },
            onClose = { closed++ },
            onInsufficientRole = { roles++ },
        )
        advanceUntilIdle()
        return Rig(budgets, vm, done, { closed }, { roles })
    }

    @Test
    fun empiezaConLosLimitesPropuestos_todosMarcados_yRefrescaElMes() = runTest {
        val rig = open()

        assertEquals(listOf("320000", "150000", "40000"), rig.state.rows.map { it.amountText })
        assertTrue(rig.state.rows.all { it.checked && it.isEditable })
        assertEquals(3, rig.state.pendingCount)
        assertEquals(listOf(month), rig.budgets.refreshed)
    }

    @Test
    fun crear_soloLasMarcadas_conLosMontosEditados_yTermina() = runTest {
        val rig = open()

        rig.vm.onAmountChange("c-food", "300000")
        rig.vm.onCheckedChange("c-fun", false)
        rig.vm.create()
        advanceUntilIdle()

        assertEquals(
            listOf(NewBudget("c-food", month, clp(300_000)), NewBudget("c-home", month, clp(150_000))),
            rig.budgets.created,
        )
        assertEquals(listOf(2 to 0), rig.done)
    }

    @Test
    fun montoUnSoloNumero_sinSumas() = runTest {
        val rig = open()

        rig.vm.onAmountChange("c-food", "100+200")

        assertEquals("100200", rig.row("c-food").amountText)
    }

    @Test
    fun montoVacioOCero_marcaElErrorYNoEnviaNada() = runTest {
        val rig = open()

        rig.vm.onAmountChange("c-food", "")
        rig.vm.onAmountChange("c-home", "0")
        rig.vm.create()
        advanceUntilIdle()

        assertEquals(AmountError.REQUIRED, rig.row("c-food").amountError)
        assertEquals(AmountError.MUST_BE_POSITIVE, rig.row("c-home").amountError)
        assertNull(rig.row("c-fun").amountError)
        assertEquals(emptyList<NewBudget>(), rig.budgets.created)

        // Escribir en el campo borra su error.
        rig.vm.onAmountChange("c-home", "1")
        assertNull(rig.row("c-home").amountError)
    }

    @Test
    fun montoDesmarcadoInvalido_noImpideCrear() = runTest {
        val rig = open()

        rig.vm.onAmountChange("c-fun", "")
        rig.vm.onCheckedChange("c-fun", false)
        rig.vm.create()
        advanceUntilIdle()

        assertEquals(2, rig.budgets.created.size)
        assertEquals(listOf(2 to 0), rig.done)
    }

    @Test
    fun sinConexion_avisaYNoCambiaNada() = runTest {
        val budgets = FakeBudgets().apply { createFailures = mutableMapOf("c-food" to BudgetFailure.Offline) }
        val rig = open(budgets = budgets)

        rig.vm.create()
        advanceUntilIdle()

        // El repositorio responde Offline sin llamar al backend; la revisión se detiene en la primera.
        assertEquals(listOf("c-food"), budgets.created.map { it.categoryId })
        assertEquals(BudgetProposalNotice.Offline, rig.state.notice)
        assertTrue(rig.state.rows.all { it.result == null && it.isPending })
        assertFalse(rig.state.isCreating)
        assertEquals(emptyList<Pair<Int, Int>>(), rig.done)
    }

    @Test
    fun duplicadoSeOmite_fallaDeRedSeReintentaSoloEsa() = runTest {
        val budgets = FakeBudgets().apply {
            createFailures = mutableMapOf("c-food" to BudgetFailure.Duplicate, "c-home" to BudgetFailure.Network)
        }
        val rig = open(budgets = budgets)

        rig.vm.create()
        advanceUntilIdle()

        assertEquals(BudgetRowResult.Skipped, rig.row("c-food").result)
        assertEquals(BudgetRowResult.Failed(BudgetFailure.Network), rig.row("c-home").result)
        assertEquals(BudgetRowResult.Created, rig.row("c-fun").result)
        assertTrue(rig.state.isRetry)
        assertEquals(1, rig.state.pendingCount)
        assertEquals(emptyList<Pair<Int, Int>>(), rig.done)

        budgets.createFailures.remove("c-home")
        budgets.created.clear()
        rig.vm.create()
        advanceUntilIdle()

        assertEquals(listOf("c-home"), budgets.created.map { it.categoryId })
        assertEquals(listOf(2 to 1), rig.done)
    }

    @Test
    fun filasCreadasUOmitidas_yaNoSeEditan() = runTest {
        val budgets = FakeBudgets().apply { createFailures = mutableMapOf("c-home" to BudgetFailure.Network) }
        val rig = open(budgets = budgets)
        rig.vm.create()
        advanceUntilIdle()

        rig.vm.onAmountChange("c-food", "1")
        rig.vm.onCheckedChange("c-food", false)

        assertEquals("320000", rig.row("c-food").amountText)
        assertTrue(rig.row("c-food").checked)
        assertFalse(rig.row("c-food").isEditable)
    }

    @Test
    fun categoriaQueRecibePresupuestoMientrasSeRevisa_quedaMarcadaYNoSeEnvia() = runTest {
        val rig = open()

        rig.budgets.flowOf(month).value = BudgetsData(listOf(Budget("b-x", "c-home", month, clp(99_000))))
        advanceUntilIdle()

        assertTrue(rig.row("c-home").alreadyBudgeted)
        assertFalse(rig.row("c-home").isPending)
        assertEquals(2, rig.state.pendingCount)

        rig.vm.create()
        advanceUntilIdle()
        assertEquals(listOf("c-food", "c-fun"), rig.budgets.created.map { it.categoryId })
        assertEquals(listOf(2 to 0), rig.done)
    }

    @Test
    fun mesQueDejaDeSerEditable_avisaYNoEnvia() = runTest {
        val rig = open(today = "2027-01-02T12:00:00Z")

        rig.vm.create()
        advanceUntilIdle()

        assertEquals(BudgetProposalNotice.MonthNotEditable, rig.state.notice)
        assertEquals(emptyList<NewBudget>(), rig.budgets.created)
        rig.vm.consumeNotice()
        assertNull(rig.state.notice)
    }

    @Test
    fun pulsacionesRepetidas_creanUnaSolaVez() = runTest {
        val budgets = FakeBudgets().apply { createGate = CompletableDeferred() }
        val rig = open(budgets = budgets)

        rig.vm.create()
        rig.vm.create()
        advanceUntilIdle()
        assertTrue(rig.state.isCreating)
        assertFalse(rig.state.canCreate)
        // Mientras crea no se edita ni se cierra.
        rig.vm.onCheckedChange("c-fun", false)
        rig.vm.requestClose()
        assertTrue(rig.row("c-fun").checked)

        budgets.createGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(3, budgets.created.size)
        assertEquals(listOf(3 to 0), rig.done)
        assertEquals(0, rig.closed())
    }

    @Test
    fun sinPermiso_seDetieneYAvisaDelRol() = runTest {
        val budgets = FakeBudgets().apply { createFailures = mutableMapOf("c-food" to BudgetFailure.NotAllowed) }
        val rig = open(budgets = budgets)

        rig.vm.create()
        advanceUntilIdle()

        assertEquals(1, budgets.created.size)
        assertEquals(BudgetProposalNotice.Failed(BudgetFailure.NotAllowed), rig.state.notice)
        assertEquals(1, rig.roles())
    }

    @Test
    fun atras_sinCambiosCierra_conCambiosPideConfirmar() = runTest {
        val untouched = open()
        untouched.vm.requestClose()
        assertEquals(1, untouched.closed())

        val edited = open()
        edited.vm.onCheckedChange("c-fun", false)
        edited.vm.requestClose()
        advanceUntilIdle()
        assertTrue(edited.state.confirmingDiscard)
        assertEquals(0, edited.closed())

        edited.vm.dismissDiscard()
        advanceUntilIdle()
        assertFalse(edited.state.confirmingDiscard)
        edited.vm.requestClose()
        edited.vm.confirmDiscard()
        assertEquals(1, edited.closed())
    }

    @Test
    fun atrasTrasCrearUnaParte_informaLoCreado() = runTest {
        val budgets = FakeBudgets().apply { createFailures = mutableMapOf("c-home" to BudgetFailure.Network) }
        val rig = open(budgets = budgets)
        rig.vm.create()
        advanceUntilIdle()

        rig.vm.requestClose()

        assertEquals(listOf(2 to 0), rig.done)
        assertEquals(0, rig.closed())
    }

    @Test
    fun limiteEnOtraMoneda_quedaVacio() = runTest {
        val other = plan.copy(items = listOf(BudgetPlanItem(food, Money(1_000, "USD"))))
        val rig = open(proposal = other)

        assertEquals("", rig.row("c-food").amountText)
    }
}
