package com.rocioplata.familyfinaiapp.ui.movements

import com.rocioplata.familyfinaiapp.domain.ai.SuggestedTransfer
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodFailure
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodResult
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Revisión de una sugerencia de IA con el formulario de movimientos (T-09 de la 015). */
@OptIn(ExperimentalCoroutinesApi::class)
class MovementFormSuggestionTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val dates = MovementDates(Clock.fixed(Instant.parse("2026-12-08T15:00:00Z"), ZoneId.of("UTC")))
    private val today = LocalDate.of(2026, 12, 8)

    private val food = Category(
        "c-food", CategoryType.EXPENSE, "Comida", "restaurant", CategoryStatus.ACTIVE,
        listOf(Tag("t-lunch", "Almuerzo", TagStatus.ACTIVE, 0), Tag("t-old", "Vieja", TagStatus.DEPRECATED, 1)),
    )
    private val oldCategory = Category("c-old", CategoryType.EXPENSE, "Vieja", "x", CategoryStatus.DEPRECATED, emptyList())
    private val salary = Category("c-salary", CategoryType.INCOME, "Sueldo", "x", CategoryStatus.ACTIVE, emptyList())
    private val card = PaymentMethod("m-card", "Tarjeta", PaymentMethodStatus.ACTIVE)
    private val cash = PaymentMethod("m-cash", "Efectivo", PaymentMethodStatus.ACTIVE)
    private val oldMethod = PaymentMethod("m-old", "Antigua", PaymentMethodStatus.DEPRECATED)

    private fun suggestion(
        type: MovementType = MovementType.EXPENSE,
        amount: Money = Money(12_500, "CLP"),
        categoryId: String? = "c-food",
        tagId: String? = "t-lunch",
        date: LocalDate = today.minusDays(1),
        title: String? = "Almuerzo",
        confidence: Double = 0.9,
    ) = AiSuggestion(
        id = "s-1", type = type, amount = amount, categoryId = categoryId, tagId = tagId, date = date, title = title,
        confidence = confidence, expiresAt = Instant.parse("2026-12-09T15:00:00Z"), input = SuggestionInput.Text("almuerzo 12500 ayer"),
    )

    private class Rig(
        val movements: FakeMovements,
        val paymentMethods: FakePaymentMethods,
        val vm: MovementFormViewModel,
        val submitted: List<NewMovement>,
        val closed: () -> Int,
        val saved: () -> Int,
        val gone: () -> Int,
    ) {
        val state get() = vm.uiState.value
    }

    private fun TestScope.review(
        suggestion: AiSuggestion = suggestion(),
        familyCurrency: String = "CLP",
        lastUsed: String? = null,
        default: PaymentMethodResult<String?> = PaymentMethodResult.Success(null),
        submitGate: CompletableDeferred<Unit>? = null,
        result: MovementSubmitResult = MovementSubmitResult.Success,
        hasOtherFamilies: Boolean = false,
    ): Rig {
        val movements = FakeMovements().apply { lastUsedPaymentMethodId = lastUsed }
        val categories = FakeCategories().apply {
            data.value = CategoriesData(listOf(food, oldCategory, salary))
        }
        val paymentMethods = FakePaymentMethods().apply {
            data.value = PaymentMethodsData(listOf(card, cash, oldMethod))
            defaultResult = default
        }
        val submitted = mutableListOf<NewMovement>()
        var closed = 0
        var saved = 0
        var gone = 0
        val vm = MovementFormViewModel(
            movements, categories, paymentMethods, "f-1", familyCurrency, dates,
            onClose = { closed++ },
            prefill = MovementPrefill.fromSuggestion(suggestion, familyCurrency, today),
            submit = { movement ->
                submitted += movement
                submitGate?.await()
                result
            },
            onSaved = { saved++ },
            onGone = { gone++ },
            hasOtherFamilies = hasOtherFamilies,
        )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return Rig(movements, paymentMethods, vm, submitted, { closed }, { saved }, { gone })
    }

    @Test
    fun valoresPropuestos_rellenanElFormularioYCerrarSinCambiosNoPideConfirmar() = runTest {
        val rig = review()
        val s = rig.state

        assertEquals(MovementType.EXPENSE, s.type)
        assertEquals("12500", s.amountText)
        assertEquals("Almuerzo", s.title)
        assertEquals("c-food", s.categoryId)
        assertEquals("t-lunch", s.tagId)
        assertEquals(today.minusDays(1), s.date)
        assertEquals("", s.note)
        assertEquals(SuggestionReview(ReviewReference.Text("almuerzo 12500 ayer"), lowConfidence = false, otherCurrency = false), s.suggestion)

        rig.vm.requestClose()

        assertFalse(rig.state.confirmingDiscard)
        assertEquals(1, rig.closed())
    }

    @Test
    fun cambiarUnValorPropuesto_pideConfirmarAlCerrar() = runTest {
        val rig = review()

        rig.vm.onAmountChange("12000")
        rig.vm.requestClose()
        advanceUntilIdle()

        assertTrue(rig.state.confirmingDiscard)
        assertEquals(0, rig.closed())
    }

    @Test
    fun ingresoSinCategoria_quedaVacioYConfirmarLaExige() = runTest {
        val rig = review(suggestion(type = MovementType.INCOME, categoryId = null, tagId = null, title = null))

        assertEquals(MovementType.INCOME, rig.state.type)
        assertEquals(listOf("c-salary"), rig.state.categories.map { it.id })
        assertNull(rig.state.categoryId)
        assertEquals("", rig.state.title)

        rig.vm.onTitleChange("Sueldo")
        rig.vm.onPaymentMethodSelect("m-cash")
        rig.vm.save()
        advanceUntilIdle()

        assertTrue(rig.state.errors.category)
        assertEquals(emptyList<NewMovement>(), rig.submitted)
    }

    @Test
    fun categoriaOEtiquetaArchivadas_quedanVacias() = runTest {
        assertNull(review(suggestion(categoryId = "c-old", tagId = null)).state.categoryId)

        val withOldTag = review(suggestion(tagId = "t-old")).state
        assertEquals("c-food", withOldTag.categoryId)
        assertNull(withOldTag.tagId)
    }

    @Test
    fun fechaFutura_pasaAHoy() = runTest {
        assertEquals(today, review(suggestion(date = today.plusDays(2))).state.date)
    }

    @Test
    fun medio_ultimoUsadoActivo_noPideElPredeterminado() = runTest {
        val rig = review(lastUsed = "m-card", default = PaymentMethodResult.Success("m-cash"))

        assertEquals("m-card", rig.state.paymentMethodId)
        assertEquals(0, rig.paymentMethods.defaultRequests)
    }

    @Test
    fun medio_ultimoUsadoArchivado_proponeElPredeterminadoActivo() = runTest {
        val rig = review(lastUsed = "m-old", default = PaymentMethodResult.Success("m-cash"))

        assertEquals("m-cash", rig.state.paymentMethodId)
        assertEquals(1, rig.paymentMethods.defaultRequests)

        // Lo propuesto no cuenta como cambio.
        rig.vm.requestClose()
        assertEquals(1, rig.closed())
    }

    @Test
    fun medio_sinUltimoNiPredeterminadoActivo_quedaVacioYConfirmarLoExige() = runTest {
        listOf(
            PaymentMethodResult.Success(null),
            PaymentMethodResult.Success("m-old"),
            PaymentMethodResult.Failure(PaymentMethodFailure.Offline),
        ).forEach { default ->
            val rig = review(default = default)

            assertNull(default.toString(), rig.state.paymentMethodId)

            rig.vm.save()
            advanceUntilIdle()
            assertTrue(default.toString(), rig.state.errors.paymentMethod)
            assertEquals(emptyList<NewMovement>(), rig.submitted)
        }
    }

    @Test
    fun otraMoneda_dejaElMontoVacioConAviso_yConservaLoDemas() = runTest {
        val rig = review(suggestion(amount = Money(12_500, "CLP")), familyCurrency = "USD")

        assertEquals("", rig.state.amountText)
        assertTrue(rig.state.suggestion?.otherCurrency == true)
        assertEquals("c-food", rig.state.categoryId)
        assertEquals("Almuerzo", rig.state.title)
    }

    @Test
    fun confianzaBaja_seIndica() = runTest {
        assertTrue(review(suggestion(confidence = 0.6)).state.suggestion?.lowConfidence == true)
        assertFalse(review(suggestion(confidence = 0.7)).state.suggestion?.lowConfidence == true)
    }

    @Test
    fun confirmar_enviaLosValoresDelFormulario_noLosDeLaIa() = runTest {
        val rig = review(lastUsed = "m-card")

        rig.vm.onAmountChange("12000+500")
        rig.vm.onTagSelect("t-lunch")
        rig.vm.onPaymentMethodSelect("m-cash")
        rig.vm.onNoteChange("con Ana")
        rig.vm.onToday()
        rig.vm.save()
        advanceUntilIdle()

        assertEquals(
            listOf(NewMovement(Money(12_500, "CLP"), "c-food", null, "m-cash", "Almuerzo", "con Ana", today)),
            rig.submitted,
        )
        assertEquals(1, rig.saved())
        assertEquals(0, rig.closed())
        assertEquals(emptyList<NewMovement>(), rig.movements.created)
    }

    @Test
    fun confirmarVariasVeces_enviaUnaSolaVez() = runTest {
        val gate = CompletableDeferred<Unit>()
        val rig = review(lastUsed = "m-card", submitGate = gate)

        rig.vm.save()
        rig.vm.save()
        advanceUntilIdle()
        rig.vm.save()
        assertTrue(rig.state.isSaving)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, rig.submitted.size)
        assertEquals(1, rig.saved())
    }

    @Test
    fun sugerenciaQueYaNoEsta_avisaPorOnGone() = runTest {
        val rig = review(lastUsed = "m-card", result = MovementSubmitResult.Gone)

        rig.vm.save()
        advanceUntilIdle()

        assertEquals(1, rig.gone())
        assertEquals(0, rig.saved())
        assertFalse(rig.state.isSaving)
    }

    @Test
    fun falloDelMovimiento_conservaElFormularioYQuitaElMedio() = runTest {
        val rig = review(
            lastUsed = "m-card",
            result = MovementSubmitResult.Failure(MovementFailure.PaymentMethodUnavailable),
        )

        rig.vm.save()
        advanceUntilIdle()

        assertEquals(MovementFailure.PaymentMethodUnavailable, rig.state.notice)
        assertFalse(rig.state.isSaving)
        assertEquals("12500", rig.state.amountText)
        assertEquals(0, rig.saved())
        assertEquals(0, rig.closed())
    }

    @Test
    fun altaNormal_noPideElPredeterminadoNiTieneSugerencia() = runTest {
        val movements = FakeMovements()
        val paymentMethods = FakePaymentMethods().apply {
            data.value = PaymentMethodsData(listOf(card))
            defaultResult = PaymentMethodResult.Success("m-card")
        }
        val vm = MovementFormViewModel(movements, FakeCategories(), paymentMethods, "f-1", "CLP", dates, onClose = {})
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()

        assertEquals(0, paymentMethods.defaultRequests)
        assertNull(vm.uiState.value.paymentMethodId)
        assertNull(vm.uiState.value.suggestion)
    }

    // --- Transferencias entre familias (021, T-26) ---

    @Test
    fun sugerenciaDeTransferencia_empiezaEnSuFormulario_yElTipoSePuedeCambiar() = runTest {
        val suggested = suggestion(type = MovementType.INCOME, categoryId = "c-salary", tagId = null)
            .copy(transfer = SuggestedTransfer(TransferDirection.IN, "f-2"))
        val rig = review(suggested, hasOtherFamilies = true)

        val entry = rig.state.transfer!!
        assertEquals("El id de la transferencia es el de la sugerencia", "s-1", entry.transferId)
        assertEquals(MovementType.INCOME, entry.draft.type)
        assertEquals("12500", entry.draft.amountText)
        assertEquals("f-2", entry.prefill?.counterpartFamilyId)

        rig.vm.onTransferLeave(entry.draft, MovementType.INCOME)
        advanceUntilIdle()
        assertNull(rig.state.transfer)
        assertEquals("c-salary", rig.state.categoryId)
        assertTrue(rig.state.offersTransfer)

        rig.vm.onTransferSelect()
        advanceUntilIdle()
        assertEquals("s-1", rig.state.transfer?.transferId)
        assertEquals("f-2", rig.state.transfer?.prefill?.counterpartFamilyId)
    }

    @Test
    fun sugerenciaNormalDeTexto_sePuedePasarATransferencia_conSuCabecera() = runTest {
        val rig = review(hasOtherFamilies = true)
        assertNull(rig.state.transfer)
        rig.vm.onAmountChange("13000")
        rig.vm.onTransferSelect()
        advanceUntilIdle()

        val entry = rig.state.transfer!!
        assertEquals("13000", entry.draft.amountText)
        assertEquals("Lo propuesto, no lo cambiado", "12500", entry.prefill?.start?.amountText)
        assertNull(entry.prefill?.counterpartFamilyId)
        assertNull(entry.prefill?.issue)
    }

    @Test
    fun unReciboNoOfreceTransferencia_niUnTextoSinOtraFamilia() = runTest {
        val receipt = suggestion().copy(input = SuggestionInput.Receipt("Lider"))
        assertFalse(review(receipt, hasOtherFamilies = true).state.offersTransfer)
        assertFalse(review().state.offersTransfer)
    }
}
