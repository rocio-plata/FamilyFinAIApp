package com.rocioplata.familyfinaiapp.ui.movements

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsData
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** «Transferencia» en «Nuevo movimiento» (021, T-15): cuándo se ofrece y qué se conserva al cambiar de tipo (CA-01). */
@OptIn(ExperimentalCoroutinesApi::class)
class MovementFormTransferTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val dates = MovementDates(Clock.fixed(Instant.parse("2026-11-16T15:00:00Z"), ZoneId.of("UTC")))
    private val yesterday = LocalDate.of(2026, 11, 15)
    private val food = Category(
        "c-food", CategoryType.EXPENSE, "Comida", null, CategoryStatus.ACTIVE, listOf(Tag("t-1", "feria", TagStatus.ACTIVE, 0)),
    )
    private val salary = Category("c-salary", CategoryType.INCOME, "Sueldo", null, CategoryStatus.ACTIVE, emptyList())
    private val card = PaymentMethod("m-card", "Tarjeta", PaymentMethodStatus.ACTIVE)
    private val movements = FakeMovements()

    private fun TestScope.create(
        hasOtherFamilies: Boolean = true,
        movementId: String? = null,
        prefill: MovementPrefill? = null,
        frequent: Proposal.MissingTransfer? = null,
    ): MovementFormViewModel {
        val categories = FakeCategories().apply { data.value = CategoriesData(listOf(food, salary)) }
        val methods = FakePaymentMethods().apply { data.value = PaymentMethodsData(listOf(card)) }
        val vm = MovementFormViewModel(
            movements, categories, methods, "f-1", "CLP", dates,
            onClose = {},
            movementId = movementId,
            prefill = prefill,
            hasOtherFamilies = hasOtherFamilies,
            frequentTransfer = frequent,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return vm
    }

    private fun TestScope.fill(vm: MovementFormViewModel) {
        vm.onAmountChange("45900")
        vm.onTitleChange("Arriendo")
        vm.onNoteChange("nota")
        vm.onYesterday()
        vm.onCategorySelect("c-food")
        vm.onTagSelect("t-1")
        advanceUntilIdle()
    }

    @Test
    fun seOfreceSoloEnUnAltaAManoConOtraFamilia() = runTest {
        assertTrue(create().uiState.value.offersTransfer)
        assertFalse(create(hasOtherFamilies = false).uiState.value.offersTransfer)
        assertFalse(create(movementId = "m-1").uiState.value.offersTransfer)
        val recurring = MovementPrefill(MovementType.EXPENSE, "1", "x", null, null, yesterday, review = null)
        assertFalse(create(prefill = recurring).uiState.value.offersTransfer)
    }

    @Test
    fun siNoSeOfrece_elegirlaNoHaceNada() = runTest {
        val vm = create(hasOtherFamilies = false)
        vm.onTransferSelect()
        advanceUntilIdle()
        assertNull(vm.uiState.value.transfer)

        vm.onOtherFamiliesChange(true)
        advanceUntilIdle()
        assertTrue("La segunda familia llegó con el formulario abierto", vm.uiState.value.offersTransfer)
    }

    @Test
    fun alElegirla_elBorradorLlevaLoEscritoYLaCategoriaDeLaFamiliaActiva() = runTest {
        val vm = create()
        movements.lastUsedPaymentMethodId = "m-card"
        fill(vm)
        vm.onTransferSelect()
        advanceUntilIdle()

        assertEquals(
            MovementDraft(MovementType.EXPENSE, "45900", "Arriendo", "nota", yesterday, "c-food", "t-1", paymentMethodId = null),
            vm.uiState.value.transfer?.draft,
        )
    }

    @Test
    fun alVolverConElMismoTipo_seConservaTodo() = runTest {
        val vm = create()
        fill(vm)
        vm.onTransferSelect()
        val draft = MovementDraft(MovementType.EXPENSE, "700", "Otro", "n2", yesterday, "c-food", "t-1", "m-card")
        vm.onTransferLeave(draft, MovementType.EXPENSE)
        advanceUntilIdle()

        with(vm.uiState.value) {
            assertNull(transfer)
            assertEquals(MovementType.EXPENSE, type)
            assertEquals(listOf("700", "Otro", "n2"), listOf(amountText, title, note))
            assertEquals(yesterday, date)
            assertEquals(listOf("c-food", "t-1", "m-card"), listOf(categoryId, tagId, paymentMethodId))
        }
    }

    @Test
    fun alVolverConElOtroTipo_seQuitaLaCategoriaYSeConservaLoDemas() = runTest {
        val vm = create()
        fill(vm)
        vm.onTransferSelect()
        advanceUntilIdle()
        vm.onTransferLeave(vm.uiState.value.transfer!!.draft, MovementType.INCOME)
        advanceUntilIdle()

        with(vm.uiState.value) {
            assertEquals(MovementType.INCOME, type)
            assertEquals("45900", amountText)
            assertNull(categoryId)
            assertNull(tagId)
        }
    }

    @Test
    fun volverAElegirla_conservaElIdYEmpiezaDesdeLoUltimoEscrito() = runTest {
        val vm = create()
        vm.onTransferSelect()
        advanceUntilIdle()
        val first = vm.uiState.value.transfer!!
        vm.onTransferLeave(first.draft, MovementType.EXPENSE)
        vm.onTitleChange("Nuevo")
        vm.onTransferSelect()
        advanceUntilIdle()
        val second = vm.uiState.value.transfer!!

        assertEquals(first.transferId, second.transferId)
        assertNotEquals(first.entry, second.entry)
        assertEquals("Nuevo", second.draft.title)
        assertNotEquals("Cada formulario tiene el suyo", first.transferId, create().also { it.onTransferSelect(); advanceUntilIdle() }.uiState.value.transfer!!.transferId)
    }

    @Test
    fun mientrasSeGuarda_noSePuedeElegir() = runTest {
        movements.createGate = CompletableDeferred()
        movements.lastUsedPaymentMethodId = "m-card"
        val vm = create()
        fill(vm)
        vm.save()
        vm.onTransferSelect()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isSaving)
        assertNull(vm.uiState.value.transfer)
    }

    @Test
    fun unaFrecuente_empiezaEnSuFormulario_yAlCambiarDeTipoSigueComoUnAltaNormal() = runTest {
        val frequent = Proposal.MissingTransfer("k", "Arriendo", "Casa", "tr-old", Money(50_000, "CLP"), yesterday, 5)
        val vm = create(frequent = frequent)
        val first = vm.uiState.value.transfer!!
        assertEquals(frequent, first.frequent)
        assertNotEquals("Se registra otra, no la última", frequent.lastTransferId, first.transferId)

        vm.onTransferLeave(first.draft.copy(title = "Otro"), MovementType.EXPENSE)
        vm.onTransferSelect()
        advanceUntilIdle()
        with(vm.uiState.value.transfer!!) {
            assertNull("Lo escrito no se sustituye por lo de la última", this.frequent)
            assertEquals("Otro", draft.title)
            assertEquals(first.transferId, transferId)
        }
    }
}
