package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.UsageMark
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Pestaña «IA»: cuota, pendientes y descartar (T-13 de la 015). */
@OptIn(ExperimentalCoroutinesApi::class)
class AiTabViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val now = Instant.parse("2026-12-08T15:00:00Z")
    private val clock = Clock.fixed(now, ZoneId.of("UTC"))
    private val usage = AiUsage(30, 3, 27, Instant.parse("2026-12-09T03:00:00Z"))

    private fun suggestion(id: String, expiresInMinutes: Long) = AiSuggestion(
        id = id, type = MovementType.EXPENSE, amount = Money(1_000, "CLP"), categoryId = null, tagId = null,
        date = LocalDate.of(2026, 12, 8), title = null, confidence = 0.5,
        expiresAt = now.plusSeconds(expiresInMinutes * 60), input = SuggestionInput.Text("texto $id"),
    )

    private class FakeAi : AiSuggestionsRepository {
        val usageFlow = MutableStateFlow<AiUsage?>(null)
        val pendingFlow = MutableStateFlow<List<AiSuggestion>?>(null)
        var usageResult: () -> AiSuggestionResult<AiUsage> = { AiSuggestionResult.Failure(AiSuggestionFailure.Network) }
        var pendingResult: () -> AiSuggestionResult<Unit> = { AiSuggestionResult.Failure(AiSuggestionFailure.Network) }
        var pendingGate: CompletableDeferred<Unit>? = null
        var discardResult: AiSuggestionResult<Unit> = AiSuggestionResult.Success(Unit)
        var discardGate: CompletableDeferred<Unit>? = null
        val discarded = mutableListOf<String>()
        var usageRefreshes = 0
        var pendingRefreshes = 0

        override val usage: Flow<AiUsage?> = usageFlow
        override fun pending(familyId: String): Flow<List<AiSuggestion>?> = pendingFlow
        override suspend fun refreshUsage(familyId: String): AiSuggestionResult<AiUsage> {
            usageRefreshes++
            return usageResult()
        }
        override suspend fun refreshPending(familyId: String): AiSuggestionResult<Unit> {
            pendingRefreshes++
            pendingGate?.await()
            return pendingResult()
        }
        override suspend fun suggest(familyId: String, text: String, supportsTransfers: Boolean) = error("No se usa")
        override suspend fun confirmTransfer(familyId: String, transfer: NewTransfer): AiSuggestionResult<Transfer> = error("No se usa")
        override suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> =
            error("No se usa")
        override suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement):
            AiSuggestionResult<Movement> = error("No se usa")
        override suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit> {
            discarded += suggestionId
            discardGate?.await()
            if (discardResult is AiSuggestionResult.Success || discardResult == AiSuggestionResult.Failure(AiSuggestionFailure.Gone)) {
                pendingFlow.value = pendingFlow.value?.filterNot { it.id == suggestionId }
            }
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

    private val ai = FakeAi()
    private val connectivity = FakeConnectivity()
    private var roleChecks = 0

    private fun viewModel() = AiTabViewModel(ai, "f-1", connectivity, onInsufficientRole = { roleChecks++ }, clock = clock)

    private fun loaded(vararg suggestions: AiSuggestion) {
        ai.usageResult = { AiSuggestionResult.Success(usage).also { ai.usageFlow.value = usage } }
        ai.pendingResult = { AiSuggestionResult.Success(Unit).also { ai.pendingFlow.value = suggestions.toList() } }
    }

    @Test
    fun carga_muestraCuotaYPendientesSinVencidasYPorVencimientoDescendente() = runTest {
        loaded(suggestion("a", 30), suggestion("vencida", 0), suggestion("b", 600))
        val vm = viewModel()
        assertEquals(AiPendingState.Loading, vm.uiState.value.pending)
        advanceUntilIdle()
        assertEquals(AiUsageState.Known(usage), vm.uiState.value.usage)
        val content = vm.uiState.value.pending as AiPendingState.Content
        assertEquals(listOf("b", "a"), content.suggestions.map { it.id })
    }

    @Test
    fun sinPendientes_estaVacia() = runTest {
        loaded()
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(AiPendingState.Empty, vm.uiState.value.pending)
    }

    @Test
    fun falloSinListaAnterior_esErrorYReintentarLaCarga() = runTest {
        ai.pendingResult = { AiSuggestionResult.Failure(AiSuggestionFailure.Offline) }
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(AiPendingState.Error(AiSuggestionFailure.Offline), vm.uiState.value.pending)
        assertEquals(AiUsageState.Unknown, vm.uiState.value.usage)
        loaded(suggestion("a", 30))
        vm.retry()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.pending is AiPendingState.Content)
        assertEquals(AiUsageState.Known(usage), vm.uiState.value.usage)
    }

    @Test
    fun falloConListaAnterior_conservaLaLista() = runTest {
        loaded(suggestion("a", 30))
        val vm = viewModel()
        advanceUntilIdle()
        ai.pendingResult = { AiSuggestionResult.Failure(AiSuggestionFailure.Network) }
        vm.retry()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.pending is AiPendingState.Content)
    }

    @Test
    fun recargaEnOnStartYAlRecuperarLaConexion_sinSolaparse() = runTest {
        loaded()
        connectivity.flow.emit(true)
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(1, ai.pendingRefreshes)
        connectivity.flow.emit(false)
        connectivity.flow.emit(true)
        advanceUntilIdle()
        assertEquals(2, ai.pendingRefreshes)
        ai.pendingGate = CompletableDeferred()
        vm.onStart()
        vm.onStart()
        advanceUntilIdle()
        assertEquals("Una recarga en curso no se repite", 3, ai.pendingRefreshes)
        ai.pendingGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(3, ai.usageRefreshes)
    }

    @Test
    fun descartar_pideConfirmarYQuitaLaSugerencia() = runTest {
        loaded(suggestion("a", 30), suggestion("b", 60))
        val vm = viewModel()
        advanceUntilIdle()
        val a = (vm.uiState.value.pending as AiPendingState.Content).suggestions.first { it.id == "a" }
        vm.requestDiscard(a)
        runCurrent()
        assertEquals(a, vm.uiState.value.confirmingDiscard)
        vm.dismissDiscard()
        runCurrent()
        assertNull(vm.uiState.value.confirmingDiscard)
        assertTrue(ai.discarded.isEmpty())

        vm.requestDiscard(a)
        vm.confirmDiscard()
        advanceUntilIdle()
        assertEquals(listOf("a"), ai.discarded)
        assertEquals(AiTabNotice.Discarded, vm.uiState.value.notice)
        assertEquals(listOf("b"), (vm.uiState.value.pending as AiPendingState.Content).suggestions.map { it.id })
    }

    @Test
    fun descartarLaUltima_dejaLaListaVacia() = runTest {
        loaded(suggestion("a", 30))
        val vm = viewModel()
        advanceUntilIdle()
        vm.requestDiscard(suggestion("a", 30))
        vm.confirmDiscard()
        advanceUntilIdle()
        assertEquals(AiPendingState.Empty, vm.uiState.value.pending)
    }

    @Test
    fun descartarUnaQueYaNoEsta_avisaYSaleDeLaLista() = runTest {
        loaded(suggestion("a", 30))
        ai.discardResult = AiSuggestionResult.Failure(AiSuggestionFailure.Gone)
        val vm = viewModel()
        advanceUntilIdle()
        vm.requestDiscard(suggestion("a", 30))
        vm.confirmDiscard()
        advanceUntilIdle()
        assertEquals(AiTabNotice.Gone, vm.uiState.value.notice)
        assertEquals(AiPendingState.Empty, vm.uiState.value.pending)
    }

    @Test
    fun descartarConFallo_avisaYConservaLaSugerencia() = runTest {
        loaded(suggestion("a", 30))
        ai.discardResult = AiSuggestionResult.Failure(AiSuggestionFailure.Offline)
        val vm = viewModel()
        advanceUntilIdle()
        vm.requestDiscard(suggestion("a", 30))
        vm.confirmDiscard()
        advanceUntilIdle()
        assertEquals(AiTabNotice.Failure(AiSuggestionFailure.Offline), vm.uiState.value.notice)
        assertTrue(vm.uiState.value.pending is AiPendingState.Content)
        vm.consumeNotice()
        runCurrent()
        assertNull(vm.uiState.value.notice)
    }

    @Test
    fun descartarRechazadoPorRol_vuelveAConsultarLaCabecera() = runTest {
        loaded(suggestion("a", 30))
        ai.discardResult = AiSuggestionResult.Failure(AiSuggestionFailure.Movement(MovementFailure.NotAllowed))
        val vm = viewModel()
        advanceUntilIdle()
        vm.requestDiscard(suggestion("a", 30))
        vm.confirmDiscard()
        advanceUntilIdle()
        assertEquals(1, roleChecks)
    }

    @Test
    fun unaSolaOperacionALaVez() = runTest {
        loaded(suggestion("a", 30), suggestion("b", 60))
        ai.discardGate = CompletableDeferred()
        val vm = viewModel()
        advanceUntilIdle()
        vm.requestDiscard(suggestion("a", 30))
        vm.confirmDiscard()
        runCurrent()
        assertEquals("a", vm.uiState.value.busyId)
        vm.requestDiscard(suggestion("b", 60))
        runCurrent()
        assertNull("No se pide confirmar otra mientras tanto", vm.uiState.value.confirmingDiscard)
        vm.confirmDiscard()
        advanceUntilIdle()
        assertEquals(listOf("a"), ai.discarded)
        ai.discardGate!!.complete(Unit)
        advanceUntilIdle()
        assertNull(vm.uiState.value.busyId)
    }
}
