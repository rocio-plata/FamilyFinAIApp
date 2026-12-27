package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.ai.SuggestedTransfer
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideInput
import com.rocioplata.familyfinaiapp.ui.transfers.TransferSubmitResult
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.UsageMark
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptCaptureFiles
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImagePreparer
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
import com.rocioplata.familyfinaiapp.ui.movements.MovementSubmitResult
import com.rocioplata.familyfinaiapp.ui.movements.ReviewReference
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
        val transfersSupported = mutableListOf<Boolean>()
        val confirmedTransfers = mutableListOf<NewTransfer>()
        var transferResult: AiSuggestionResult<Transfer> = AiSuggestionResult.Failure(AiSuggestionFailure.Unknown)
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
        override suspend fun suggest(familyId: String, text: String, supportsTransfers: Boolean): AiSuggestionResult<AiSuggestion> {
            suggested += text
            transfersSupported += supportsTransfers
            suggestGate?.await()
            return suggestResult
        }
        var receiptResult: AiSuggestionResult<AiSuggestion> = AiSuggestionResult.Failure(AiSuggestionFailure.Unknown)
        val receiptsSent = mutableListOf<ReceiptImage>()
        override suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> {
            receiptsSent += image
            suggestGate?.await()
            return receiptResult
        }
        override suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement) =
            confirmResult.also { confirmed += suggestionId }
        override suspend fun confirmTransfer(familyId: String, transfer: NewTransfer): AiSuggestionResult<Transfer> {
            confirmedTransfers += transfer
            return transferResult
        }
        override suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit> {
            discarded += suggestionId
            discardGate?.await()
            return discardResult
        }
        override suspend fun clear() = Unit
        override fun usageMark() = UsageMark(0)
        override fun updateUsage(usage: AiUsage, mark: UsageMark) = Unit
        override suspend fun markUsageExhausted(
            familyId: String,
            resetsAt: Instant?,
            mark: UsageMark,
        ) = Unit
    }

    /** Preparador falso: cada URI espera su compuerta si la tiene y devuelve su resultado (por defecto, una imagen). */
    private class FakePreparer : ReceiptImagePreparer {
        val images = mutableMapOf<String, ReceiptImage>()
        val failing = mutableSetOf<String>()
        val gates = mutableMapOf<String, CompletableDeferred<Unit>>()
        val prepared = mutableListOf<String>()
        val cancelled = mutableListOf<String>()

        override suspend fun prepare(uri: String): AiSuggestionResult<ReceiptImage> {
            prepared += uri
            try {
                gates[uri]?.await()
            } catch (e: kotlinx.coroutines.CancellationException) {
                cancelled += uri
                throw e
            }
            if (uri in failing) return AiSuggestionResult.Failure(AiSuggestionFailure.UnreadableImage)
            return AiSuggestionResult.Success(images.getOrPut(uri) { ReceiptImage(uri.toByteArray()) })
        }
    }

    private class FakeFiles : ReceiptCaptureFiles {
        private var next = 0
        val deleted = mutableListOf<String>()
        override fun newCaptureUri(): String = "content://receipts/capture-${++next}.jpg"
        override fun delete(uri: String) {
            deleted += uri
        }
    }

    private val ai = FakeAi()
    private val preparer = FakePreparer()
    private val files = FakeFiles()
    private val connectivity = FakeConnectivity()
    private val exits = mutableListOf<AiTextExit>()
    private var roleChecks = 0

    private fun viewModel(initialSuggestionId: String? = null) = AiTextViewModel(
        repository = ai, familyId = "f-1", familyCurrency = "CLP", dates = dates, connectivity = connectivity,
        onExit = { exits += it }, onInsufficientRole = { roleChecks++ }, initialSuggestionId = initialSuggestionId,
        clock = clock, receiptPreparer = preparer, receiptFiles = files,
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

    // --- Recibo: foto en vista previa (T-06 de la 017) ---

    private val gallery = "content://media/picker/0/1"

    private fun receiptSuggestion(id: String = "r-1") = suggestion(id).copy(
        amount = Money(34_990, "CLP"), title = "Lider", confidence = 0.6, input = SuggestionInput.Receipt("Lider"),
    )

    @Test
    fun elegirFoto_quedaEnVistaPreviaSinLlamarAlBackendYConservaElTexto() = runTest {
        ai.usageResult = { AiSuggestionResult.Success(available()) }
        val vm = viewModel()
        advanceUntilIdle()
        val refreshes = ai.usageRefreshes
        vm.onTextChange("almuerzo")

        vm.onReceiptPicked(gallery)
        assertTrue(vm.uiState.value.isPreparingReceipt)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.isPreparingReceipt)
        assertEquals(gallery, String(state.receipt!!.image.bytes))
        assertEquals("almuerzo", state.text)
        assertTrue(ai.receiptsSent.isEmpty())
        assertTrue(ai.suggested.isEmpty())
        assertEquals(refreshes, ai.usageRefreshes)
        assertEquals(AiUsageState.Known(available()), state.usage)
        assertTrue(state.canSuggestReceipt)
        assertTrue("La galería no es nuestra: no se borra", files.deleted.isEmpty())
    }

    @Test
    fun galeriaSinSeleccion_noCambiaNada() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        val before = vm.uiState.value

        vm.onReceiptPicked(null)
        advanceUntilIdle()

        assertEquals(before, vm.uiState.value)
        assertTrue(preparer.prepared.isEmpty())
    }

    @Test
    fun camaraConFoto_preparaElArchivoYDespuesLoBorra() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        val uri = files.newCaptureUri()

        vm.onCaptureRequested(uri)
        assertEquals(uri, vm.uiState.value.pendingCaptureUri)
        vm.onCaptureResult(taken = true)
        advanceUntilIdle()

        assertEquals(listOf(uri), preparer.prepared)
        assertEquals(listOf(uri), files.deleted)
        assertNull(vm.uiState.value.pendingCaptureUri)
        assertEquals(uri, String(vm.uiState.value.receipt!!.image.bytes))
    }

    @Test
    fun camaraCancelada_noCambiaNadaYBorraElArchivoVacio() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()
        val receipt = vm.uiState.value.receipt
        val uri = files.newCaptureUri()

        vm.onCaptureRequested(uri)
        vm.onCaptureResult(taken = false)
        advanceUntilIdle()

        assertEquals(listOf(uri), files.deleted)
        assertEquals(listOf(gallery), preparer.prepared)
        assertEquals(receipt, vm.uiState.value.receipt)
        assertNull(vm.uiState.value.pendingCaptureUri)
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun otraCamaraPedidaAntesDeVolver_borraElArchivoAnterior() = runTest {
        val vm = viewModel()
        val first = files.newCaptureUri()
        val second = files.newCaptureUri()

        vm.onCaptureRequested(first)
        vm.onCaptureRequested(second)

        assertEquals(listOf(first), files.deleted)
        assertEquals(second, vm.uiState.value.pendingCaptureUri)
    }

    @Test
    fun otraFotoDuranteLaPreparacion_cancelaLaAnteriorYQuedaLaNueva() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        val slow = files.newCaptureUri()
        preparer.gates[slow] = CompletableDeferred()
        vm.onCaptureRequested(slow)
        vm.onCaptureResult(taken = true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isPreparingReceipt)

        vm.onReceiptPicked(gallery)
        advanceUntilIdle()

        assertEquals(listOf(slow), preparer.cancelled)
        assertEquals("El archivo de la cámara se borra aunque se cancele", listOf(slow), files.deleted)
        assertFalse(vm.uiState.value.isPreparingReceipt)
        assertEquals(gallery, String(vm.uiState.value.receipt!!.image.bytes))
    }

    @Test
    fun cadaFotoTieneSuIdentificador() = runTest {
        val vm = viewModel()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()
        val first = vm.uiState.value.receipt!!.id
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.receipt!!.id != first)
    }

    @Test
    fun quitar_vaciaLaFoto() = runTest {
        val vm = viewModel()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()

        vm.removeReceipt()

        assertNull(vm.uiState.value.receipt)
        assertFalse(vm.uiState.value.canSuggestReceipt)
    }

    @Test
    fun imagenIlegible_avisaYNoQuedaEnVistaPrevia() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        preparer.failing += gallery

        vm.onReceiptPicked(gallery)
        advanceUntilIdle()

        assertNull(vm.uiState.value.receipt)
        assertFalse(vm.uiState.value.isPreparingReceipt)
        assertEquals(AiTextNotice.Failure(AiSuggestionFailure.UnreadableImage), vm.uiState.value.notice)
    }

    @Test
    fun imagenIlegibleAlCambiarFoto_conservaLaAnterior() = runTest {
        val vm = viewModel()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()
        val receipt = vm.uiState.value.receipt
        val broken = "content://media/picker/0/2"
        preparer.failing += broken

        vm.onReceiptPicked(broken)
        advanceUntilIdle()

        assertEquals(receipt, vm.uiState.value.receipt)
        assertEquals(AiTextNotice.Failure(AiSuggestionFailure.UnreadableImage), vm.uiState.value.notice)
    }

    @Test
    fun duranteLaPreparacion_noSePuedeDictarNiElegirOtraNiSugerirElRecibo() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        preparer.gates[gallery] = CompletableDeferred()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()

        val state = vm.uiState.value
        assertFalse(state.canDictate)
        assertFalse(state.canChooseReceipt)
        assertFalse(state.canSuggestReceipt)
        preparer.gates.getValue(gallery).complete(Unit)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.canDictate)
        assertTrue(vm.uiState.value.canChooseReceipt)
    }

    @Test
    fun cerrarConFotoYSinTexto_pideConfirmar() = runTest {
        val vm = viewModel()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()

        vm.requestClose()

        assertTrue(vm.uiState.value.confirmingExit)
        assertTrue(exits.isEmpty())
        vm.confirmExit()
        assertEquals(listOf(AiTextExit.Closed), exits)
    }

    @Test
    fun cerrarMientrasSePreparaLaFoto_pideConfirmar() = runTest {
        val vm = viewModel()
        preparer.gates[gallery] = CompletableDeferred()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()

        vm.requestClose()

        assertTrue(vm.uiState.value.confirmingExit)
    }

    @Test
    fun conLaCuotaAgotada_laFotoSeVePeroNoSePuedeSugerir() = runTest {
        ai.usageResult = { AiSuggestionResult.Success(available().copy(used = 20, remaining = 0)) }
        val vm = viewModel()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()

        assertTrue(vm.uiState.value.receipt != null)
        assertFalse(vm.uiState.value.canSuggestReceipt)
        vm.suggestReceipt()
        advanceUntilIdle()
        assertTrue(ai.receiptsSent.isEmpty())
    }

    @Test
    fun alTerminarLaRuta_seBorraElArchivoDeLaCamaraPendiente() = runTest {
        val store = ViewModelStore()
        val vm = ViewModelProvider.create(store, viewModelFactory { initializer { viewModel() } })[AiTextViewModel::class]
        val uri = files.newCaptureUri()
        vm.onCaptureRequested(uri)

        store.clear()

        assertEquals(listOf(uri), files.deleted)
    }

    // --- Recibo: sugerencia y revisión (T-07 de la 017) ---

    private suspend fun kotlinx.coroutines.test.TestScope.withReceipt(): AiTextViewModel {
        ai.usageResult = { AiSuggestionResult.Success(available()) }
        val vm = viewModel()
        vm.onReceiptPicked(gallery)
        advanceUntilIdle()
        return vm
    }

    @Test
    fun sugerirDesdeElRecibo_abreLaRevisionConComercioImagenYConcepto() = runTest {
        val vm = withReceipt()
        val image = vm.uiState.value.receipt!!.image
        ai.receiptResult = AiSuggestionResult.Success(receiptSuggestion())

        vm.suggestReceipt()
        assertTrue(vm.uiState.value.isSuggesting)
        assertFalse(vm.uiState.value.canDictate)
        assertFalse(vm.uiState.value.canChooseReceipt)
        advanceUntilIdle()

        assertEquals(listOf(image), ai.receiptsSent)
        val reviewing = vm.uiState.value.reviewing!!
        assertEquals(ReviewOrigin.TEXT, reviewing.origin)
        assertEquals(ReviewReference.Receipt("Lider", image), reviewing.prefill.review?.reference)
        assertEquals("Lider", reviewing.prefill.title)
        assertEquals(MovementType.EXPENSE, reviewing.prefill.type)
        assertFalse(vm.uiState.value.isSuggesting)
        assertTrue(ai.suggested.isEmpty())
    }

    @Test
    fun sinFoto_noEnviaNada() = runTest {
        val vm = viewModel()
        advanceUntilIdle()
        vm.suggestReceipt()
        advanceUntilIdle()
        assertTrue(ai.receiptsSent.isEmpty())
    }

    @Test
    fun dosToquesSeguidos_envianUnaSolaVez_yNoSeMezclaConElTexto() = runTest {
        val vm = withReceipt()
        vm.onTextChange("almuerzo 12500")
        ai.suggestGate = CompletableDeferred()
        ai.receiptResult = AiSuggestionResult.Success(receiptSuggestion())

        vm.suggestReceipt()
        vm.suggestReceipt()
        vm.suggest()
        advanceUntilIdle()
        ai.suggestGate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, ai.receiptsSent.size)
        assertTrue(ai.suggested.isEmpty())
    }

    @Test
    fun cerrarYDescartarLaRevision_vuelvenConLaFotoEnVistaPrevia() = runTest {
        val vm = withReceipt()
        val receipt = vm.uiState.value.receipt
        ai.receiptResult = AiSuggestionResult.Success(receiptSuggestion())
        vm.suggestReceipt()
        advanceUntilIdle()

        vm.onReviewClosed()
        assertNull(vm.uiState.value.reviewing)
        assertEquals(receipt, vm.uiState.value.receipt)

        vm.suggestReceipt()
        advanceUntilIdle()
        vm.requestDiscardSuggestion()
        vm.confirmDiscardSuggestion()
        advanceUntilIdle()
        assertEquals(listOf("r-1"), ai.discarded)
        assertNull(vm.uiState.value.reviewing)
        assertEquals(receipt, vm.uiState.value.receipt)
        assertEquals(AiTextNotice.Discarded, vm.uiState.value.notice)
        assertTrue(exits.isEmpty())
    }

    @Test
    fun confirmarLaRevisionDelRecibo_terminaConGuardado() = runTest {
        val vm = withReceipt()
        ai.receiptResult = AiSuggestionResult.Success(receiptSuggestion())
        vm.suggestReceipt()
        advanceUntilIdle()
        ai.confirmResult = AiSuggestionResult.Success(
            Movement(
                id = "mv-1", type = MovementType.EXPENSE, amount = Money(34_990, "CLP"), categoryId = "c-food",
                tagId = null, paymentMethodId = "m-card", title = "Lider", note = null, date = LocalDate.of(2026, 12, 7),
                recordedBy = "u-1", createdAt = now,
            ),
        )

        assertEquals(MovementSubmitResult.Success, vm.confirm(newMovement))
        vm.onReviewSaved()

        assertEquals(listOf("r-1"), ai.confirmed)
        assertEquals(listOf(AiTextExit.Saved), exits)
    }

    @Test
    fun cadaFalloAlEnviarElRecibo_conservaLaFotoYAvisa() = runTest {
        val cases = listOf(
            AiSuggestionFailure.Offline to true,
            AiSuggestionFailure.Network to true,
            AiSuggestionFailure.ProviderUnavailable to true,
            AiSuggestionFailure.UnreadableReceipt to false,
            AiSuggestionFailure.UnsupportedImage to false,
            AiSuggestionFailure.UsageLimit(resetsAt) to false,
        )
        val vm = withReceipt()
        val receipt = vm.uiState.value.receipt

        cases.forEach { (failure, retry) ->
            ai.receiptResult = AiSuggestionResult.Failure(failure)
            vm.suggestReceipt()
            advanceUntilIdle()
            val state = vm.uiState.value
            assertEquals("$failure", AiTextNotice.Failure(failure, canRetryReceipt = retry), state.notice)
            assertEquals("$failure", receipt, state.receipt)
            assertNull(state.reviewing)
            assertFalse(state.isSuggesting)
            vm.consumeNotice()
        }
        assertEquals(cases.size, ai.receiptsSent.size)
        assertTrue("Reintentar envía la misma foto", ai.receiptsSent.all { it === receipt!!.image })
    }

    @Test
    fun origenLista_pendienteDeRecibo_muestraElComercioSinImagen() = runTest {
        ai.pendingFlow.value = listOf(receiptSuggestion())
        val vm = viewModel(initialSuggestionId = "r-1")
        advanceUntilIdle()

        val reviewing = vm.uiState.value.reviewing!!
        assertEquals(ReviewOrigin.LIST, reviewing.origin)
        assertEquals(ReviewReference.Receipt("Lider", null), reviewing.prefill.review?.reference)
    }

    @Test
    fun fotoQueLlegaConUnaRevisionAbierta_seIgnoraYBorraElArchivo() = runTest {
        val vm = withReceipt()
        val receipt = vm.uiState.value.receipt
        ai.receiptResult = AiSuggestionResult.Success(receiptSuggestion())
        vm.suggestReceipt()
        advanceUntilIdle()
        val uri = files.newCaptureUri()

        vm.onCaptureRequested(uri)
        vm.onCaptureResult(taken = true)
        advanceUntilIdle()

        assertEquals(listOf(uri), files.deleted)
        assertEquals(receipt, vm.uiState.value.receipt)
    }

    // --- Transferencias entre familias (021, T-26) ---

    private val newTransfer = NewTransfer(
        id = "s-1", direction = TransferDirection.OUT, counterpartFamilyId = "f-2", amount = Money(50_000, "CLP"),
        title = "Arriendo", note = null, date = LocalDate.of(2026, 12, 8),
        own = TransferSideInput("c-1", null, "m-1"), counterpart = TransferSideInput("c-2", null, "m-2"),
    )

    @Test
    fun conOtraFamilia_laSugerenciaAdmiteTransferencias_yLaRevisionLaLleva() = runTest {
        val transfer = SuggestedTransfer(TransferDirection.OUT, "f-2")
        ai.suggestResult = AiSuggestionResult.Success(suggestion().copy(transfer = transfer))
        val vm = viewModel()
        advanceUntilIdle()
        vm.onTextChange("pasé 50 mil a Casa")
        vm.suggest()
        advanceUntilIdle()
        assertEquals(transfer, vm.uiState.value.reviewing?.prefill?.transfer)
        assertEquals("s-1", vm.uiState.value.reviewing?.prefill?.suggestionId)

        vm.onReviewClosed()
        assertEquals("pasé 50 mil a Casa", vm.uiState.value.text)
        vm.onOtherFamiliesChange(true)
        vm.suggest()
        advanceUntilIdle()
        assertEquals(listOf(false, true), ai.transfersSupported)
    }

    @Test
    fun desdeLaLista_unaTransferenciaSeAbreEnLaRevision() = runTest {
        val transfer = SuggestedTransfer(TransferDirection.IN, "f-2")
        ai.pendingFlow.value = listOf(suggestion().copy(transfer = transfer))
        val vm = viewModel(initialSuggestionId = "s-1")
        advanceUntilIdle()
        assertEquals(transfer, vm.uiState.value.reviewing?.prefill?.transfer)
        assertEquals(MovementType.INCOME, vm.uiState.value.reviewing?.prefill?.type)
    }

    @Test
    fun confirmarTransferencia_traduceElResultadoParaSuFormulario() = runTest {
        val vm = reviewingFromText()
        val cases = mapOf(
            AiSuggestionFailure.Gone to TransferSubmitResult.Gone,
            AiSuggestionFailure.Offline to
                TransferSubmitResult.Failure(TransferFailure.Movement(MovementFailure.Offline)),
            AiSuggestionFailure.Transfer(TransferFailure.CounterpartNotAccessible) to
                TransferSubmitResult.Failure(TransferFailure.CounterpartNotAccessible),
        )
        cases.forEach { (failure, expected) ->
            ai.transferResult = AiSuggestionResult.Failure(failure)
            assertEquals(expected, vm.confirmTransfer(newTransfer))
        }
        assertEquals(cases.size, ai.confirmedTransfers.size)
        assertTrue(ai.confirmed.isEmpty())
    }
}
