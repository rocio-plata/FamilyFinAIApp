package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
import com.rocioplata.familyfinaiapp.ui.movements.MovementSubmitResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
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

/** «Escribir con IA» y la revisión encima (T-11 de la 015). */
@OptIn(ExperimentalCoroutinesApi::class)
class AiTextViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val now = Instant.parse("2026-12-08T15:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("UTC"))
    private val dates = MovementDates(clock)
    private val resetsAt = Instant.parse("2026-12-09T03:00:00Z")

    private fun suggestion(id: String = "s-1", expiresAt: Instant = now.plusSeconds(3600)) = AiSuggestion(
        id = id, type = MovementType.EXPENSE, amount = Money(12_500, "CLP"), categoryId = "c-food", tagId = null,
        date = LocalDate.of(2026, 12, 7), title = "Almuerzo", confidence = 0.9, expiresAt = expiresAt,
        input = SuggestionInput.Text("almuerzo 12500 ayer"),
    )

    private val newMovement = NewMovement(
        amount = Money(12_500, "CLP"), categoryId = "c-food", tagId = null, paymentMethodId = "m-card",
        title = "Almuerzo", note = null, date = LocalDate.of(2026, 12, 7),
    )

    private class FakeAi : AiSuggestionsRepository {
        val usageFlow = MutableStateFlow<AiUsage?>(null)
        val pendingFlow = MutableStateFlow<List<AiSuggestion>?>(null)
        var usageResult: () -> AiSuggestionResult<AiUsage> = { AiSuggestionResult.Failure(AiSuggestionFailure.Network) }
        var pendingRefresh: () -> Unit = {}
        var suggestResult: AiSuggestionResult<AiSuggestion> = AiSuggestionResult.Failure(AiSuggestionFailure.Unknown)
        var suggestGate: CompletableDeferred<Unit>? = null
        var confirmResult: AiSuggestionResult<Movement> = AiSuggestionResult.Failure(AiSuggestionFailure.Unknown)
        var discardResult: AiSuggestionResult<Unit> = AiSuggestionResult.Success(Unit)
        var discardGate: CompletableDeferred<Unit>? = null
        val suggested = mutableListOf<String>()
        val confirmed = mutableListOf<String>()
        val discarded = mutableListOf<String>()
        var usageRefreshes = 0
        var pendingRefreshes = 0

        override val usage: Flow<AiUsage?> = usageFlow
        override fun pending(familyId: String): Flow<List<AiSuggestion>?> = pendingFlow
        override suspend fun refreshUsage(familyId: String): AiSuggestionResult<AiUsage> {
            usageRefreshes++
            return usageResult().also { if (it is AiSuggestionResult.Success) usageFlow.value = it.value }
        }
        override suspend fun refreshPending(familyId: String): AiSuggestionResult<Unit> {
            pendingRefreshes++
            pendingRefresh()
            return AiSuggestionResult.Success(Unit)
        }
        override suspend fun suggest(familyId: String, text: String): AiSuggestionResult<AiSuggestion> {
            suggested += text
            suggestGate?.await()
            return suggestResult
        }
        override suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> =
            error("No se usa")
        override suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement) =
            confirmResult.also { confirmed += suggestionId }
        override suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit> {
            discarded += suggestionId
            discardGate?.await()
            return discardResult
        }
        override suspend fun clear() = Unit
    }

    private val ai = FakeAi()
    private val connectivity = FakeConnectivity()
    private val exits = mutableListOf<AiTextExit>()
    private var roleChecks = 0

    private fun viewModel(initialSuggestionId: String? = null) = AiTextViewModel(
        repository = ai, familyId = "f-1", familyCurrency = "CLP", dates = dates, connectivity = connectivity,
        onExit = { exits += it }, onInsufficientRole = { roleChecks++ }, initialSuggestionId = initialSuggestionId,
        clock = clock,
    )

    private fun available() = AiUsage(limit = 20, used = 3, remaining = 17, resetsAt = resetsAt)

    // --- Cuota (RF-03) ---

    @Test
    fun cuotaDisponible_seMuestraYPermiteSugerir() = runTest {
        ai.usageResult = { AiSuggestionResult.Success(available()) }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(AiUsageState.Known(available()), vm.uiState.value.usage)
        vm.onTextChange("almuerzo 12500")
        assertTrue(vm.uiState.value.canSuggest)
    }

    @Test
    fun cuotaAgotada_noPermiteSugerir() = runTest {
        ai.usageResult = { AiSuggestionResult.Success(available().copy(used = 20, remaining = 0)) }
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo 12500")
        assertFalse(vm.uiState.value.canSuggest)
        vm.suggest()
        advanceUntilIdle()
        assertTrue(ai.suggested.isEmpty())
    }

    @Test
    fun cuotaSinConsultar_quedaDesconocidaYPermiteSugerir() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(AiUsageState.Unknown, vm.uiState.value.usage)
        vm.onTextChange("almuerzo 12500")
        assertTrue(vm.uiState.value.canSuggest)
    }

    @Test
    fun limiteAlcanzadoAlSugerir_agotaLaCuotaYConservaElTexto() = runTest {
        ai.usageResult = { AiSuggestionResult.Success(available()) }
        val vm = viewModel()
        advanceUntilIdle()
        ai.suggestResult = AiSuggestionResult.Failure(AiSuggestionFailure.UsageLimit(resetsAt))
        vm.onTextChange("almuerzo 12500")
        vm.suggest()
        // El repositorio marca la cuota agotada ante un 429.
        ai.usageFlow.value = available().copy(used = 20, remaining = 0)
        advanceUntilIdle()
        val state = vm.uiState.value
        assertEquals("almuerzo 12500", state.text)
        assertEquals(AiTextNotice.Failure(AiSuggestionFailure.UsageLimit(resetsAt)), state.notice)
        assertTrue(state.usage.isExhausted)
        assertFalse(state.canSuggest)
    }

    @Test
    fun alVolverAPrimerPlanoYAlRecuperarLaConexion_recargaLaCuota() = runTest {
        connectivity.flow.emit(true)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(1, ai.usageRefreshes)
        connectivity.flow.emit(false)
        connectivity.flow.emit(true)
        advanceUntilIdle()
        assertEquals(2, ai.usageRefreshes)
        vm.onStart()
        advanceUntilIdle()
        assertEquals(3, ai.usageRefreshes)
    }

    // --- Sugerir (RF-02) ---

    @Test
    fun textoFueraDeRango_noSugiere() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("   ")
        assertFalse(vm.uiState.value.canSuggest)
        vm.onTextChange("a".repeat(501))
        assertTrue(vm.uiState.value.isTooLong)
        assertFalse(vm.uiState.value.canSuggest)
        vm.onTextChange(" " + "a".repeat(500))
        assertFalse("Pasado de 500 con espacios tampoco", vm.uiState.value.canSuggest)
        vm.suggest()
        advanceUntilIdle()
        assertTrue(ai.suggested.isEmpty())
    }

    @Test
    fun sugerirCorrecto_abreLaRevisionConOrigenTextoYEnviaElTextoRecortado() = runTest {
        ai.suggestResult = AiSuggestionResult.Success(suggestion())
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("  almuerzo 12500 ayer  ")
        vm.suggest()
        advanceUntilIdle()
        assertEquals(listOf("almuerzo 12500 ayer"), ai.suggested)
        val reviewing = vm.uiState.value.reviewing!!
        assertEquals("s-1", reviewing.suggestion.id)
        assertEquals(ReviewOrigin.TEXT, reviewing.origin)
        assertEquals("12500", reviewing.prefill.amountText)
        assertFalse(vm.uiState.value.isSuggesting)
    }

    @Test
    fun cadaFalloAlSugerir_avisaYConservaElTexto() = runTest {
        val failures = listOf(
            AiSuggestionFailure.Offline, AiSuggestionFailure.Network, AiSuggestionFailure.Unparseable,
            AiSuggestionFailure.ProviderUnavailable, AiSuggestionFailure.InvalidData, AiSuggestionFailure.Unknown,
            AiSuggestionFailure.UsageLimit(null),
        )
        val vm = viewModel()
        advanceUntilIdle()
        failures.forEach { failure ->
            ai.suggestResult = AiSuggestionResult.Failure(failure)
            vm.onTextChange("almuerzo 12500")
            vm.suggest()
            advanceUntilIdle()
            val state = vm.uiState.value
            assertEquals(AiTextNotice.Failure(failure), state.notice)
            assertEquals("almuerzo 12500", state.text)
            assertNull(state.reviewing)
            assertFalse(state.isSuggesting)
            vm.consumeNotice()
        }
        assertEquals(0, roleChecks)
    }

    @Test
    fun rechazoPorRol_vuelveAConsultarLaCabecera() = runTest {
        ai.suggestResult = AiSuggestionResult.Failure(AiSuggestionFailure.Movement(MovementFailure.NotAllowed))
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo 12500")
        vm.suggest()
        advanceUntilIdle()
        assertEquals(1, roleChecks)
    }

    @Test
    fun unaSolaOperacionALaVez() = runTest {
        ai.suggestGate = CompletableDeferred()
        ai.suggestResult = AiSuggestionResult.Success(suggestion())
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo 12500")
        vm.suggest()
        assertTrue(vm.uiState.value.isSuggesting)
        vm.suggest()
        vm.requestClose()
        vm.manualEntry()
        advanceUntilIdle()
        assertEquals(1, ai.suggested.size)
        assertTrue(exits.isEmpty())
        ai.suggestGate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isSuggesting)
    }

    // --- Dictado por voz (016) ---

    @Test
    fun dictarConElCampoVacio_rellenaElCampoYAvisa() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onDictationResult(DictationResult.Recognized("gasté 18500 en farmacia"))
        assertEquals("gasté 18500 en farmacia", vm.uiState.value.text)
        assertEquals(AiTextNotice.DictationAdded, vm.uiState.value.notice)
    }

    @Test
    fun dictarConTextoEscrito_loAnadeAlFinalYConservaLoAnterior() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo")
        vm.onDictationResult(DictationResult.Recognized("12500 con tarjeta"))
        assertEquals("almuerzo 12500 con tarjeta", vm.uiState.value.text)
    }

    @Test
    fun dictar_noPideSugerenciaNiCambiaLaCuota() = runTest {
        ai.usageResult = { AiSuggestionResult.Success(available()) }
        val vm = viewModel()
        advanceUntilIdle()
        val refreshes = ai.usageRefreshes
        vm.onDictationResult(DictationResult.Recognized("almuerzo 12500"))
        advanceUntilIdle()
        assertTrue(ai.suggested.isEmpty())
        assertNull(vm.uiState.value.reviewing)
        assertEquals(AiUsageState.Known(available()), vm.uiState.value.usage)
        assertEquals(refreshes, ai.usageRefreshes)
    }

    @Test
    fun dictarPasandoDe500_seAnadeEnteroYNoSePuedeSugerirHastaRecortar() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("a".repeat(495))
        vm.onDictationResult(DictationResult.Recognized("farmacia"))
        val state = vm.uiState.value
        assertEquals(504, state.length)
        assertTrue(state.text.endsWith(" farmacia"))
        assertTrue(state.isTooLong)
        assertFalse(state.canSuggest)
        vm.onTextChange(state.text.take(500))
        assertTrue(vm.uiState.value.canSuggest)
    }

    @Test
    fun noReconocido_avisaYNoCambiaElCampo_cancelado_niAvisaNiCambia() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo")
        vm.onDictationResult(DictationResult.NotRecognized)
        assertEquals("almuerzo", vm.uiState.value.text)
        assertEquals(AiTextNotice.DictationFailed, vm.uiState.value.notice)
        vm.consumeNotice()
        vm.onDictationResult(DictationResult.Cancelled)
        assertEquals("almuerzo", vm.uiState.value.text)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun conLaCuotaAgotadaSePuedeDictar() = runTest {
        ai.usageResult = { AiSuggestionResult.Success(available().copy(used = 20, remaining = 0)) }
        val vm = viewModel()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canDictate)
        vm.onDictationResult(DictationResult.Recognized("almuerzo"))
        assertEquals("almuerzo", vm.uiState.value.text)
    }

    @Test
    fun duranteUnaSugerencia_noSePuedeDictarYUnResultadoSeIgnora() = runTest {
        ai.suggestGate = CompletableDeferred()
        ai.suggestResult = AiSuggestionResult.Failure(AiSuggestionFailure.Unknown)
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo 12500")
        vm.suggest()
        assertFalse(vm.uiState.value.canDictate)
        vm.onDictationResult(DictationResult.Recognized("con tarjeta"))
        assertEquals("almuerzo 12500", vm.uiState.value.text)
        ai.suggestGate!!.complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canDictate)
        assertEquals(listOf("almuerzo 12500"), ai.suggested)
    }

    @Test
    fun conUnaRevisionAbierta_unResultadoSeIgnora() = runTest {
        ai.suggestResult = AiSuggestionResult.Success(suggestion())
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo 12500 ayer")
        vm.suggest()
        advanceUntilIdle()
        vm.onDictationResult(DictationResult.Recognized("con tarjeta"))
        assertEquals("almuerzo 12500 ayer", vm.uiState.value.text)
        assertNull(vm.uiState.value.notice)
    }

    // --- Salir del texto ---

    @Test
    fun cerrarSinTexto_saleSinPreguntar() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.requestClose()
        assertEquals(listOf(AiTextExit.Closed), exits)
    }

    @Test
    fun cerrarConTexto_pideConfirmar() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo")
        vm.requestClose()
        assertTrue(vm.uiState.value.confirmingExit)
        assertTrue(exits.isEmpty())
        vm.dismissExit()
        assertFalse(vm.uiState.value.confirmingExit)
        vm.requestClose()
        vm.confirmExit()
        assertEquals(listOf(AiTextExit.Closed), exits)
    }

    @Test
    fun registrarAMano_cambiaAlAltaSinEnviarElTexto() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo 12500")
        vm.manualEntry()
        assertEquals(listOf(AiTextExit.ManualEntry), exits)
        assertTrue(ai.suggested.isEmpty())
    }

    // --- Revisión con origen «texto» ---

    private suspend fun kotlinx.coroutines.test.TestScope.reviewingFromText(): AiTextViewModel {
        ai.suggestResult = AiSuggestionResult.Success(suggestion())
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("almuerzo 12500 ayer")
        vm.suggest()
        advanceUntilIdle()
        return vm
    }

    @Test
    fun origenTexto_cerrarLaRevisionVuelveAlTextoSinDescartar() = runTest {
        val vm = reviewingFromText()
        vm.onReviewClosed()
        assertNull(vm.uiState.value.reviewing)
        assertEquals("almuerzo 12500 ayer", vm.uiState.value.text)
        assertTrue(ai.discarded.isEmpty())
        assertTrue(exits.isEmpty())
    }

    @Test
    fun origenTexto_descartarVuelveAlTextoConAviso() = runTest {
        val vm = reviewingFromText()
        vm.confirmDiscardSuggestion()
        advanceUntilIdle()
        assertTrue("Sin confirmar no se descarta", ai.discarded.isEmpty())
        vm.requestDiscardSuggestion()
        assertTrue(vm.uiState.value.confirmingDiscard)
        vm.confirmDiscardSuggestion()
        advanceUntilIdle()
        assertEquals(listOf("s-1"), ai.discarded)
        assertNull(vm.uiState.value.reviewing)
        assertEquals(AiTextNotice.Discarded, vm.uiState.value.notice)
        assertTrue(exits.isEmpty())
    }

    @Test
    fun origenTexto_descartarQueFallaSigueEnLaRevision() = runTest {
        val vm = reviewingFromText()
        ai.discardResult = AiSuggestionResult.Failure(AiSuggestionFailure.Offline)
        vm.requestDiscardSuggestion()
        vm.confirmDiscardSuggestion()
        advanceUntilIdle()
        assertEquals("s-1", vm.uiState.value.reviewing?.suggestion?.id)
        assertEquals(AiTextNotice.Failure(AiSuggestionFailure.Offline), vm.uiState.value.notice)
        assertFalse(vm.uiState.value.isDiscarding)
    }

    @Test
    fun origenTexto_descartarUnaQueYaNoEsta_vuelveAlTextoConAvisoGone() = runTest {
        val vm = reviewingFromText()
        ai.discardResult = AiSuggestionResult.Failure(AiSuggestionFailure.Gone)
        vm.requestDiscardSuggestion()
        vm.confirmDiscardSuggestion()
        advanceUntilIdle()
        assertNull(vm.uiState.value.reviewing)
        assertEquals(AiTextNotice.Gone, vm.uiState.value.notice)
    }

    @Test
    fun descartar_unaSolaVez() = runTest {
        val vm = reviewingFromText()
        ai.discardGate = CompletableDeferred()
        vm.requestDiscardSuggestion()
        vm.confirmDiscardSuggestion()
        assertTrue(vm.uiState.value.isDiscarding)
        vm.requestDiscardSuggestion()
        vm.confirmDiscardSuggestion()
        advanceUntilIdle()
        assertEquals(1, ai.discarded.size)
        ai.discardGate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isDiscarding)
    }

    @Test
    fun origenTexto_goneAlConfirmar_vuelveAlTextoConAviso() = runTest {
        val vm = reviewingFromText()
        ai.confirmResult = AiSuggestionResult.Failure(AiSuggestionFailure.Gone)
        assertEquals(MovementSubmitResult.Gone, vm.confirm(newMovement))
        vm.onReviewGone()
        assertNull(vm.uiState.value.reviewing)
        assertEquals(AiTextNotice.Gone, vm.uiState.value.notice)
        assertTrue(exits.isEmpty())
    }

    @Test
    fun confirmar_traduceElResultadoParaElFormulario() = runTest {
        val vm = reviewingFromText()
        val cases = mapOf<AiSuggestionFailure, MovementFailure>(
            AiSuggestionFailure.Movement(MovementFailure.PaymentMethodUnavailable) to
                MovementFailure.PaymentMethodUnavailable,
            AiSuggestionFailure.Offline to MovementFailure.Offline,
            AiSuggestionFailure.Network to MovementFailure.Network,
            AiSuggestionFailure.CategoryRequired to MovementFailure.CategoryUnavailable,
            AiSuggestionFailure.ProviderUnavailable to MovementFailure.Unknown,
        )
        cases.forEach { (failure, expected) ->
            ai.confirmResult = AiSuggestionResult.Failure(failure)
            assertEquals(MovementSubmitResult.Failure(expected), vm.confirm(newMovement))
        }
        ai.confirmResult = AiSuggestionResult.Success(
            Movement(
                id = "m-1", type = MovementType.EXPENSE, amount = newMovement.amount, categoryId = "c-food",
                tagId = null, paymentMethodId = "m-card", title = "Almuerzo", note = null, date = newMovement.date,
                recordedBy = "u-1", createdAt = now,
            ),
        )
        assertEquals(MovementSubmitResult.Success, vm.confirm(newMovement))
        assertTrue(ai.confirmed.all { it == "s-1" })
        vm.onReviewSaved()
        assertEquals(listOf(AiTextExit.Saved), exits)
    }

    @Test
    fun reabrirUnaSugerencia_cambiaElNumeroDeApertura() = runTest {
        val vm = reviewingFromText()
        val first = vm.uiState.value.reviewing!!.opening
        vm.onReviewClosed()
        vm.suggest()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.reviewing!!.opening > first)
    }

    // --- Revisión con origen «lista» ---

    @Test
    fun origenLista_abreLaSugerenciaYaCargada() = runTest {
        ai.pendingFlow.value = listOf(suggestion())
        val vm = viewModel(initialSuggestionId = "s-1")
        assertTrue(vm.uiState.value.isOpeningSuggestion)
        advanceUntilIdle()
        assertEquals(ReviewOrigin.LIST, vm.uiState.value.reviewing?.origin)
        assertFalse(vm.uiState.value.isOpeningSuggestion)
        assertEquals(0, ai.pendingRefreshes)
    }

    @Test
    fun origenLista_sinPendientesCargadas_lasDescarga() = runTest {
        ai.pendingRefresh = { ai.pendingFlow.value = listOf(suggestion()) }
        val vm = viewModel(initialSuggestionId = "s-1")
        advanceUntilIdle()
        assertEquals(1, ai.pendingRefreshes)
        assertEquals("s-1", vm.uiState.value.reviewing?.suggestion?.id)
    }

    @Test
    fun origenLista_sugerenciaQueYaNoEstaOVencida_terminaConGone() = runTest {
        ai.pendingFlow.value = listOf(suggestion(expiresAt = now))
        viewModel(initialSuggestionId = "s-1")
        advanceUntilIdle()
        assertEquals(listOf(AiTextExit.Gone), exits)
        exits.clear()
        viewModel(initialSuggestionId = "s-otra")
        advanceUntilIdle()
        assertEquals(listOf(AiTextExit.Gone), exits)
    }

    @Test
    fun origenLista_cerrarDescartarYGone_terminanLaRuta() = runTest {
        ai.pendingFlow.value = listOf(suggestion())
        val closed = viewModel(initialSuggestionId = "s-1")
        advanceUntilIdle()
        closed.onReviewClosed()
        assertEquals(listOf(AiTextExit.Closed), exits)

        exits.clear()
        val discarded = viewModel(initialSuggestionId = "s-1")
        advanceUntilIdle()
        discarded.requestDiscardSuggestion()
        discarded.confirmDiscardSuggestion()
        advanceUntilIdle()
        assertEquals(listOf(AiTextExit.Discarded), exits)

        exits.clear()
        val gone = viewModel(initialSuggestionId = "s-1")
        advanceUntilIdle()
        gone.onReviewGone()
        assertEquals(listOf(AiTextExit.Gone), exits)
    }
}
