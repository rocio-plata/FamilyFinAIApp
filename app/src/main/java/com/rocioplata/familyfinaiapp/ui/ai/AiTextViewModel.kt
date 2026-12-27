package com.rocioplata.familyfinaiapp.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiReview
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptCaptureFiles
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImagePreparer
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.ui.movements.MovementPrefill
import com.rocioplata.familyfinaiapp.ui.movements.MovementSubmitResult
import com.rocioplata.familyfinaiapp.ui.transfers.TransferSubmitResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import java.time.Clock

/**
 * «Escribir con IA» de [familyId] (RF-02, RF-03) y la revisión de una sugerencia encima (RF-04 a RF-10). Con
 * [initialSuggestionId] (tocada en la lista de la pestaña «IA») empieza ya en la revisión y, al cerrarla o descartarla,
 * termina la ruta. Una sola operación a la vez: `isSuggesting` e `isDiscarding` se fijan antes de lanzar la corrutina;
 * confirmar lo controla el formulario.
 *
 * El recibo (017): la foto tomada o elegida se prepara con [receiptPreparer] y queda en vista previa sin enviarse
 * (RF-02); «Sugerir desde el recibo» la envía y abre la revisión con origen `TEXT`, así que descartar o cerrar vuelve con
 * la foto (RF-07). Los archivos de la cámara se borran al cancelarla, tras prepararlos y al terminar la ruta (RF-10).
 */
class AiTextViewModel(
    private val repository: AiSuggestionsRepository,
    private val familyId: String,
    /** Moneda de la familia: el monto de una sugerencia en otra se deja vacío (CA-19). */
    private val familyCurrency: String?,
    private val dates: MovementDates,
    connectivity: ConnectivityObserver,
    private val onExit: (AiTextExit) -> Unit,
    private val onInsufficientRole: () -> Unit = {},
    private val initialSuggestionId: String? = null,
    private val clock: Clock = Clock.systemUTC(),
    private val receiptPreparer: ReceiptImagePreparer,
    private val receiptFiles: ReceiptCaptureFiles,
    /** La persona tiene otra familia: el texto puede ser una transferencia (RF-13 de la 021). */
    private var hasOtherFamilies: Boolean = false,
) : ViewModel() {
    private val state = MutableStateFlow(AiTextUiState(isOpeningSuggestion = initialSuggestionId != null))
    val uiState: StateFlow<AiTextUiState> = state.asStateFlow()

    private var openings = 0
    private var usageFailed = false
    private var drafts = 0
    private var preparation: Job? = null

    init {
        viewModelScope.launch {
            repository.usage.collect { usage ->
                state.update { it.copy(usage = usageStateOf(usage)) }
            }
        }
        viewModelScope.launch {
            var first = true
            connectivity.isOnline.collect { isOnline ->
                // La primera emisión es el estado de partida: solo se recarga al recuperar la conexión.
                if (isOnline && !first) refreshUsage()
                first = false
            }
        }
        refreshUsage()
        initialSuggestionId?.let { id -> viewModelScope.launch { openFromList(id) } }
    }

    /** Al volver a primer plano se actualiza la cuota. */
    fun onStart() = refreshUsage()

    /** Las familias de la persona cambiaron con la pantalla abierta. */
    fun onOtherFamiliesChange(hasOtherFamilies: Boolean) {
        this.hasOtherFamilies = hasOtherFamilies
    }

    fun onTextChange(text: String) = state.update { it.copy(text = text) }

    /**
     * Resultado del diálogo de voz (RF-03, RF-07): lo reconocido se añade al final del texto, sin recortarlo (RF-04), y no
     * pide ninguna sugerencia. Si llega durante una sugerencia o con una revisión abierta se ignora, para no cambiar un
     * texto ya enviado.
     */
    fun onDictationResult(result: DictationResult) = state.update { current ->
        if (!current.canDictate || current.reviewing != null || current.isOpeningSuggestion) return@update current
        when (result) {
            is DictationResult.Recognized -> current.copy(
                text = AiReview.appendDictation(current.text, result.text),
                notice = AiTextNotice.DictationAdded,
            )
            DictationResult.NotRecognized -> current.copy(notice = AiTextNotice.DictationFailed)
            DictationResult.Cancelled -> current
        }
    }

    fun suggest() {
        val current = state.value
        if (!current.canSuggest || current.reviewing != null) return
        if (!state.compareAndSet(current, current.copy(isSuggesting = true, notice = null))) return
        val text = current.text.trim()
        viewModelScope.launch {
            val result = guarded { repository.suggest(familyId, text, supportsTransfers = hasOtherFamilies) }
            when (result) {
                is AiSuggestionResult.Success -> state.update {
                    it.copy(isSuggesting = false, reviewing = reviewingOf(result.value, ReviewOrigin.TEXT))
                }
                is AiSuggestionResult.Failure -> {
                    state.update { it.copy(isSuggesting = false, notice = AiTextNotice.Failure(result.failure)) }
                    if (result.failure == AiSuggestionFailure.Movement(MovementFailure.NotAllowed)) onInsufficientRole()
                }
            }
        }
    }

    /**
     * Se va a abrir la cámara del sistema con [uri] (un archivo de [ReceiptCaptureFiles]): se guarda para saber qué
     * preparar al volver, también si la actividad se recrea (CA-13 de la 017).
     */
    fun onCaptureRequested(uri: String) {
        val previous = state.value.pendingCaptureUri
        state.update { it.copy(pendingCaptureUri = uri) }
        if (previous != null && previous != uri) receiptFiles.delete(previous)
    }

    /** Volvió la cámara: con foto se prepara; cancelada no cambia nada y se borra el archivo vacío (CA-12). */
    fun onCaptureResult(taken: Boolean) {
        val uri = state.value.pendingCaptureUri ?: return
        state.update { it.copy(pendingCaptureUri = null) }
        if (taken) prepareReceipt(uri, isCapture = true) else receiptFiles.delete(uri)
    }

    /** Foto elegida de la galería; sin selección ([uri] nulo) no cambia nada (CA-12). */
    fun onReceiptPicked(uri: String?) {
        if (uri != null) prepareReceipt(uri, isCapture = false)
    }

    /** «Quitar»: la foto deja de estar en vista previa. */
    fun removeReceipt() {
        if (state.value.isSuggesting) return
        preparation?.cancel()
        preparation = null
        state.update { it.copy(receipt = null, isPreparingReceipt = false) }
    }

    /**
     * «Sugerir desde el recibo» (RF-04, RF-05 de la 017): envía la foto preparada y abre la revisión con ella en memoria.
     * Un fallo deja la foto en vista previa para reintentar o cambiarla (CA-11).
     */
    fun suggestReceipt() {
        val current = state.value
        val receipt = current.receipt
        if (receipt == null || !current.canSuggestReceipt || current.reviewing != null) return
        if (!state.compareAndSet(current, current.copy(isSuggesting = true, isSuggestingReceipt = true, notice = null))) return
        viewModelScope.launch {
            val result = guarded { repository.suggestFromReceipt(familyId, receipt.image) }
            when (result) {
                is AiSuggestionResult.Success -> state.update {
                    it.copy(
                        isSuggesting = false,
                        isSuggestingReceipt = false,
                        reviewing = reviewingOf(result.value, ReviewOrigin.TEXT, receiptImage = receipt.image),
                    )
                }
                is AiSuggestionResult.Failure -> {
                    val notice = AiTextNotice.Failure(result.failure, canRetryReceipt = result.failure in RETRYABLE)
                    state.update { it.copy(isSuggesting = false, isSuggestingReceipt = false, notice = notice) }
                    if (result.failure == AiSuggestionFailure.Movement(MovementFailure.NotAllowed)) onInsufficientRole()
                }
            }
        }
    }

    /** Lo que hace «Confirmar» en la revisión: confirma la sugerencia con los valores del formulario (RF-07). */
    suspend fun confirm(movement: NewMovement): MovementSubmitResult {
        val suggestion = state.value.reviewing?.suggestion ?: return MovementSubmitResult.Gone
        return when (val result = repository.confirm(familyId, suggestion.id, movement)) {
            is AiSuggestionResult.Success -> MovementSubmitResult.Success
            is AiSuggestionResult.Failure -> when (val failure = result.failure) {
                AiSuggestionFailure.Gone -> MovementSubmitResult.Gone
                else -> MovementSubmitResult.Failure(failure.asMovementFailure())
            }
        }
    }

    /** «Confirmar» con «Transferencia» elegida (RF-14 de la 021): [transfer] lleva el id de la sugerencia. */
    suspend fun confirmTransfer(transfer: NewTransfer): TransferSubmitResult =
        when (val result = repository.confirmTransfer(familyId, transfer)) {
            is AiSuggestionResult.Success -> TransferSubmitResult.Success
            is AiSuggestionResult.Failure -> when (val failure = result.failure) {
                AiSuggestionFailure.Gone -> TransferSubmitResult.Gone
                is AiSuggestionFailure.Transfer -> TransferSubmitResult.Failure(failure.failure)
                else -> TransferSubmitResult.Failure(TransferFailure.Movement(failure.asMovementFailure()))
            }
        }

    /** El formulario guardó el movimiento. */
    fun onReviewSaved() {
        state.update { it.copy(reviewing = null) }
        onExit(AiTextExit.Saved)
    }

    /** El formulario se cerró sin confirmar: la sugerencia sigue pendiente (RF-10). */
    fun onReviewClosed() = leaveReview(textNotice = null, listExit = AiTextExit.Closed)

    /** Al confirmar, la sugerencia ya no estaba (CA-14). */
    fun onReviewGone() = leaveReview(textNotice = AiTextNotice.Gone, listExit = AiTextExit.Gone)

    fun requestDiscardSuggestion() = state.update {
        if (it.reviewing == null || it.isDiscarding) it else it.copy(confirmingDiscard = true)
    }

    fun dismissDiscardSuggestion() = state.update { it.copy(confirmingDiscard = false) }

    fun confirmDiscardSuggestion() {
        val current = state.value
        val reviewing = current.reviewing ?: return
        if (!current.confirmingDiscard || current.isDiscarding) return
        if (!state.compareAndSet(current, current.copy(confirmingDiscard = false, isDiscarding = true, notice = null))) {
            return
        }
        viewModelScope.launch {
            val result = guarded { repository.discard(familyId, reviewing.suggestion.id) }
            state.update { it.copy(isDiscarding = false) }
            when {
                result is AiSuggestionResult.Success ->
                    leaveReview(textNotice = AiTextNotice.Discarded, listExit = AiTextExit.Discarded)
                (result as AiSuggestionResult.Failure).failure == AiSuggestionFailure.Gone ->
                    leaveReview(textNotice = AiTextNotice.Gone, listExit = AiTextExit.Gone)
                else -> state.update { it.copy(notice = AiTextNotice.Failure(result.failure)) }
            }
        }
    }

    /**
     * Atrás o «X» en la pantalla del texto: con algo escrito o una foto se pide confirmar (SPEC, «Cancelar o volver
     * atrás»; RF-02 de la 017).
     */
    fun requestClose() {
        val current = state.value
        if (current.reviewing != null || current.isSuggesting) return
        val hasReceipt = current.receipt != null || current.isPreparingReceipt
        if (current.text.isNotBlank() || hasReceipt) state.update { it.copy(confirmingExit = true) } else onExit(AiTextExit.Closed)
    }

    fun confirmExit() {
        if (state.value.confirmingExit) onExit(AiTextExit.Closed)
    }

    fun dismissExit() = state.update { it.copy(confirmingExit = false) }

    /** «Registrar a mano» (RF-03): se cambia al alta de la 007; lo escrito no se envía. */
    fun manualEntry() {
        if (state.value.isSuggesting) return
        onExit(AiTextExit.ManualEntry)
    }

    fun consumeNotice() = state.update { it.copy(notice = null) }

    /** Al terminar la ruta no queda ninguna foto de la cámara (RF-10 de la 017). */
    override fun onCleared() {
        state.value.pendingCaptureUri?.let(receiptFiles::delete)
    }

    /**
     * Prepara la foto (RF-03 de la 017). Una foto nueva reemplaza la preparación en curso; mientras se sugiere o se revisa
     * no se acepta. Una foto que no se puede preparar avisa y conserva la anterior. El archivo de la cámara se borra al
     * terminar, también si se cancela.
     */
    private fun prepareReceipt(uri: String, isCapture: Boolean) {
        val current = state.value
        if (current.isSuggesting || current.reviewing != null) {
            if (isCapture) receiptFiles.delete(uri)
            return
        }
        preparation?.cancel()
        state.update { it.copy(isPreparingReceipt = true, notice = null) }
        // Perezosa: `preparation` ya la apunta cuando empieza, aunque el preparador no llegue a suspender.
        val job = viewModelScope.launch(start = CoroutineStart.LAZY) {
            val self = coroutineContext.job
            val result = try {
                receiptPreparer.prepare(uri)
            } finally {
                if (isCapture) receiptFiles.delete(uri)
                // Si otra foto ya la reemplazó, esa lleva su propio indicador.
                if (preparation === self) state.update { it.copy(isPreparingReceipt = false) }
            }
            when (result) {
                is AiSuggestionResult.Success -> state.update { it.copy(receipt = ReceiptDraft(++drafts, result.value)) }
                is AiSuggestionResult.Failure -> state.update { it.copy(notice = AiTextNotice.Failure(result.failure)) }
            }
        }
        preparation = job
        job.start()
    }

    private fun refreshUsage() {
        viewModelScope.launch {
            val result = guarded { repository.refreshUsage(familyId) }
            usageFailed = result is AiSuggestionResult.Failure
            if (usageFailed) state.update { it.copy(usage = usageStateOf(repository.usage.first())) }
        }
    }

    private fun usageStateOf(usage: AiUsage?): AiUsageState = when {
        usage != null -> AiUsageState.Known(usage)
        usageFailed -> AiUsageState.Unknown
        else -> AiUsageState.Loading
    }

    /** Abierta desde la lista: se busca en las pendientes (se descargan si aún no están). */
    private suspend fun openFromList(id: String) {
        val loaded = repository.pending(familyId).first() ?: run {
            guarded { repository.refreshPending(familyId) }
            repository.pending(familyId).first()
        }
        val suggestion = loaded?.firstOrNull { it.id == id }?.takeIf { !AiReview.isExpired(it, clock.instant()) }
        if (suggestion == null) {
            state.update { it.copy(isOpeningSuggestion = false) }
            onExit(AiTextExit.Gone)
            return
        }
        state.update { it.copy(isOpeningSuggestion = false, reviewing = reviewingOf(suggestion, ReviewOrigin.LIST)) }
    }

    private fun reviewingOf(suggestion: AiSuggestion, origin: ReviewOrigin, receiptImage: ReceiptImage? = null) = AiReviewing(
        suggestion = suggestion,
        prefill = MovementPrefill.fromSuggestion(suggestion, familyCurrency, dates.today(), receiptImage),
        origin = origin,
        opening = ++openings,
    )

    private fun leaveReview(textNotice: AiTextNotice?, listExit: AiTextExit) {
        val origin = state.value.reviewing?.origin ?: return
        if (origin == ReviewOrigin.LIST) {
            onExit(listExit)
        } else {
            state.update { it.copy(reviewing = null, confirmingDiscard = false, notice = textNotice) }
        }
    }

    /** Una cancelación deja la operación sin terminar: se relanza tras soltar los indicadores. */
    private suspend fun <T> guarded(block: suspend () -> AiSuggestionResult<T>): AiSuggestionResult<T> = try {
        block()
    } catch (e: CancellationException) {
        state.update { it.copy(isSuggesting = false, isSuggestingReceipt = false, isDiscarding = false) }
        throw e
    }

    /** Los fallos de IA que no son del movimiento se muestran en el formulario con su equivalente más cercano. */
    private fun AiSuggestionFailure.asMovementFailure(): MovementFailure = when (this) {
        is AiSuggestionFailure.Movement -> failure
        AiSuggestionFailure.Offline -> MovementFailure.Offline
        AiSuggestionFailure.Network -> MovementFailure.Network
        AiSuggestionFailure.CategoryRequired -> MovementFailure.CategoryUnavailable
        AiSuggestionFailure.InvalidData -> MovementFailure.InvalidData
        AiSuggestionFailure.Unauthorized -> MovementFailure.Unauthorized
        AiSuggestionFailure.Gone, AiSuggestionFailure.Unparseable, AiSuggestionFailure.ProviderUnavailable,
        AiSuggestionFailure.UnreadableReceipt, AiSuggestionFailure.UnsupportedImage, AiSuggestionFailure.UnreadableImage,
        is AiSuggestionFailure.UsageLimit, is AiSuggestionFailure.Transfer, AiSuggestionFailure.Unknown,
        -> MovementFailure.Unknown
    }

    private companion object {
        /** Fallos del envío del recibo que se pueden reintentar con la misma foto (CA-11 de la 017). */
        val RETRYABLE = setOf(
            AiSuggestionFailure.Offline,
            AiSuggestionFailure.Network,
            AiSuggestionFailure.ProviderUnavailable,
        )
    }
}
