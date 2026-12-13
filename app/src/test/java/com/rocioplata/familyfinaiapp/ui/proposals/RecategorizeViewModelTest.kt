package com.rocioplata.familyfinaiapp.ui.proposals

import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.CategoryChange
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementChanges
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.ui.movements.FakeCategories
import com.rocioplata.familyfinaiapp.ui.movements.FakeMovements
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
import java.time.Instant
import java.time.LocalDate

/** «Mover» de una propuesta de ordenar categorías (T-12 de la 019: RF-13, CA-07, CA-12). */
@OptIn(ExperimentalCoroutinesApi::class)
class RecategorizeViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun category(id: String, name: String, status: CategoryStatus = CategoryStatus.ACTIVE) =
        Category(id, CategoryType.EXPENSE, name, null, status, emptyList())
    private val transport = category("c-transport", "Transporte")
    private val other = category("c-other", "Otros")

    private fun movement(id: String, day: Int) = Movement(
        id = id, type = MovementType.EXPENSE, amount = Money(5_000, "CLP"), categoryId = "c-other", tagId = null,
        paymentMethodId = "p-1", title = "Uber", note = null, date = LocalDate.of(2026, 12, day), recordedBy = "u-1",
        createdAt = Instant.parse("2026-12-01T12:00:00Z"),
    )

    private val proposal = Proposal.Recategorize(
        key = "recategorize|uber|EXPENSE|c-transport", title = "Uber", type = MovementType.EXPENSE, target = transport,
        targetTagId = "t-app", movements = listOf(movement("m-1", 3), movement("m-2", 7), movement("m-3", 9)),
        habitualCount = 12,
    )
    private val change = MovementChanges(category = CategoryChange("c-transport", "t-app"))

    private class Rig(
        val movements: FakeMovements,
        val categories: FakeCategories,
        val vm: RecategorizeViewModel,
        val done: List<Int>,
        val closed: () -> Int,
        val roles: () -> Int,
    ) {
        val state get() = vm.uiState.value
        fun row(id: String) = state.rows.single { it.movement.id == id }
    }

    private fun TestScope.open(movements: FakeMovements = FakeMovements()): Rig {
        val categories = FakeCategories().apply { data.value = CategoriesData(listOf(transport, other)) }
        val done = mutableListOf<Int>()
        var closed = 0
        var roles = 0
        val vm = RecategorizeViewModel(
            movements, categories, "f-1", proposal,
            onDone = { done += it },
            onClose = { closed++ },
            onInsufficientRole = { roles++ },
        )
        advanceUntilIdle()
        return Rig(movements, categories, vm, done, { closed }, { roles })
    }

    @Test
    fun empiezaConTodosMarcados_yLaCategoriaActualDeCadaUno() = runTest {
        val rig = open()

        assertEquals(listOf("m-1", "m-2", "m-3"), rig.state.rows.map { it.movement.id })
        assertTrue(rig.state.rows.all { it.checked && it.currentCategory == other })
        assertEquals(3, rig.state.pendingCount)
        assertTrue(rig.state.canMove)
    }

    @Test
    fun mueveSoloLosMarcados_conDestinoYEtiqueta_ySoloLaCategoria() = runTest {
        val rig = open()

        rig.vm.onCheckedChange("m-2", false)
        rig.vm.move()
        advanceUntilIdle()

        assertEquals(
            listOf(FakeMovements.Edit("m-1", change), FakeMovements.Edit("m-3", change)),
            rig.movements.edited,
        )
        assertEquals(listOf(2), rig.done)
    }

    @Test
    fun sinConexion_avisaYNoSigue() = runTest {
        val movements = FakeMovements().apply { editFailure = MovementFailure.Offline }
        val rig = open(movements)

        rig.vm.move()
        advanceUntilIdle()

        // El repositorio responde Offline sin llamar al backend; no se intenta el resto.
        assertEquals(1, movements.edited.size)
        assertEquals(RecategorizeNotice.Offline, rig.state.notice)
        assertTrue(rig.state.rows.all { it.result == null })
        assertFalse(rig.state.isMoving)
        assertEquals(emptyList<Int>(), rig.done)
    }

    @Test
    fun falloParcial_yReintentarSoloLoQueFalta() = runTest {
        val movements = FakeMovements().apply { editFailures["m-2"] = MovementFailure.Network }
        val rig = open(movements)

        rig.vm.move()
        advanceUntilIdle()

        assertEquals(MoveResult.Moved, rig.row("m-1").result)
        assertEquals(MoveResult.Failed(MovementFailure.Network), rig.row("m-2").result)
        assertEquals(MoveResult.Moved, rig.row("m-3").result)
        assertTrue(rig.state.isRetry)
        assertEquals(1, rig.state.pendingCount)
        assertEquals(emptyList<Int>(), rig.done)

        movements.editFailures.clear()
        movements.edited.clear()
        rig.vm.move()
        advanceUntilIdle()

        assertEquals(listOf("m-2"), movements.edited.map { it.movementId })
        assertEquals(listOf(3), rig.done)
    }

    @Test
    fun movidosNoSeDesmarcan() = runTest {
        val movements = FakeMovements().apply { editFailures["m-2"] = MovementFailure.Network }
        val rig = open(movements)
        rig.vm.move()
        advanceUntilIdle()

        rig.vm.onCheckedChange("m-1", false)

        assertTrue(rig.row("m-1").checked)
    }

    @Test
    fun destinoArchivadoMientrasSeRevisa_noSePuedeMover() = runTest {
        val rig = open()

        rig.categories.data.value = CategoriesData(listOf(transport.copy(status = CategoryStatus.DEPRECATED), other))
        advanceUntilIdle()

        assertFalse(rig.state.targetAvailable)
        assertFalse(rig.state.canMove)
        rig.vm.move()
        advanceUntilIdle()
        assertEquals(RecategorizeNotice.TargetUnavailable, rig.state.notice)
        assertEquals(emptyList<FakeMovements.Edit>(), rig.movements.edited)
    }

    @Test
    fun destinoRechazadoPorElBackend_detieneElRestoYVuelveALeerCategorias() = runTest {
        val movements = FakeMovements().apply { editFailures["m-1"] = MovementFailure.CategoryUnavailable }
        val rig = open(movements)
        val refreshes = rig.categories.refreshes

        rig.vm.move()
        advanceUntilIdle()

        assertEquals(1, movements.edited.size)
        assertEquals(RecategorizeNotice.TargetUnavailable, rig.state.notice)
        assertEquals(refreshes + 1, rig.categories.refreshes)
        rig.vm.consumeNotice()
        assertNull(rig.state.notice)
    }

    @Test
    fun movimientoBorrado_cuentaComoResuelto() = runTest {
        val movements = FakeMovements().apply { editFailures["m-1"] = MovementFailure.NotFound }
        val rig = open(movements)

        rig.vm.move()
        advanceUntilIdle()

        assertEquals(MoveResult.Gone, rig.row("m-1").result)
        assertEquals(listOf(2), rig.done)
    }

    @Test
    fun todosBorrados_cierraSinAviso() = runTest {
        val movements = FakeMovements().apply { editFailure = MovementFailure.NotFound }
        val rig = open(movements)

        rig.vm.move()
        advanceUntilIdle()

        assertEquals(emptyList<Int>(), rig.done)
        assertEquals(1, rig.closed())
    }

    @Test
    fun pulsacionesRepetidas_muevenUnaSolaVez() = runTest {
        val movements = FakeMovements().apply { editGate = CompletableDeferred() }
        val rig = open(movements)

        rig.vm.move()
        rig.vm.move()
        advanceUntilIdle()
        assertTrue(rig.state.isMoving)
        rig.vm.onCheckedChange("m-3", false)
        rig.vm.requestClose()
        assertTrue(rig.row("m-3").checked)

        movements.editGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals(3, movements.edited.size)
        assertEquals(listOf(3), rig.done)
        assertEquals(0, rig.closed())
    }

    @Test
    fun sinPermiso_seDetieneYAvisaDelRol() = runTest {
        val movements = FakeMovements().apply { editFailure = MovementFailure.NotAllowed }
        val rig = open(movements)

        rig.vm.move()
        advanceUntilIdle()

        assertEquals(1, movements.edited.size)
        assertEquals(RecategorizeNotice.Failed(MovementFailure.NotAllowed), rig.state.notice)
        assertEquals(1, rig.roles())
    }

    @Test
    fun atras_sinMoverCierra_trasMoverUnaParteInforma() = runTest {
        val untouched = open()
        untouched.vm.onCheckedChange("m-1", false)
        untouched.vm.requestClose()
        assertEquals(1, untouched.closed())

        val movements = FakeMovements().apply { editFailures["m-2"] = MovementFailure.Network }
        val partial = open(movements)
        partial.vm.move()
        advanceUntilIdle()
        partial.vm.requestClose()
        assertEquals(listOf(2), partial.done)
        assertEquals(0, partial.closed())
    }
}
