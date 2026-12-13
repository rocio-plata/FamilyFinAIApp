package com.rocioplata.familyfinaiapp.ui.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiReview
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantHistory
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantRepository
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantRole
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantTurn
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.ui.ai.AiUsageState
import com.rocioplata.familyfinaiapp.ui.ai.DictationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Chat del Asistente de [familyId] (RF-05 a RF-14). La conversación vive solo aquí: la clave del ViewModel lleva la
 * apertura de la ruta, así que salir la descarta sin preguntar (RF-10). Una sola pregunta a la vez: [AssistantChatUiState.pending]
 * se fija antes de lanzar la corrutina. Una pregunta que falla vuelve al campo y no entra en el historial (RF-08).
 */
class AssistantChatViewModel(
    private val assistant: AssistantRepository,
    private val aiSuggestions: AiSuggestionsRepository,
    private val familyId: String,
    private val dates: MovementDates,
    connectivity: ConnectivityObserver,
    private val onInsufficientRole: () -> Unit = {},
) : ViewModel() {
    private val state = MutableStateFlow(AssistantChatUiState())
    val uiState: StateFlow<AssistantChatUiState> = state.asStateFlow()

    private var nextId = 0L
    private var usageFailed = false

    init {
        aiSuggestions.usage.onEach { usage -> state.update { it.copy(usage = usageStateOf(usage)) } }.launchIn(viewModelScope)
        // La primera emisión es el estado de partida: solo se recarga al recuperar la conexión.
        connectivity.isOnline.drop(1).filter { it }.onEach { refreshUsage() }.launchIn(viewModelScope)
        refreshUsage()
    }

    /** Al volver a primer plano se actualiza la cuota. */
    fun onStart() = refreshUsage()

    fun onInputChange(text: String) = state.update { if (it.pending == null) it.copy(input = text) else it }

    /** Un ejemplo reemplaza lo escrito y no se envía (RF-11). */
    fun onExample(text: String) = onInputChange(text)

    /** Lo dictado se añade al final, sin recortar ni enviar (RF-14); con una pregunta en curso se ignora. */
    fun onDictationResult(result: DictationResult) = state.update { current ->
        if (!current.canDictate) return@update current
        when (result) {
            is DictationResult.Recognized -> current.copy(
                input = AiReview.appendDictation(current.input, result.text),
                notice = AssistantChatNotice.DictationAdded,
            )
            DictationResult.NotRecognized -> current.copy(notice = AssistantChatNotice.DictationFailed)
            DictationResult.Cancelled -> current
        }
    }

    fun send() {
        val current = state.value
        if (!current.canSend) return
        val question = current.input.trim()
        val history = AssistantHistory.recent(current.messages.map(::turnOf))
        val message = ChatMessage.User(nextId++, question)
        val sending = current.copy(messages = current.messages + message, input = "", pending = question, notice = null)
        if (!state.compareAndSet(current, sending)) return
        viewModelScope.launch {
            val result = try {
                assistant.ask(familyId, question, dates.today(), history)
            } catch (e: CancellationException) {
                state.update { it.withoutPending(message) }
                throw e
            }
            when (result) {
                is AssistantResult.Success -> state.update {
                    it.copy(messages = it.messages + ChatMessage.Assistant(nextId++, result.value), pending = null)
                }
                is AssistantResult.Failure -> {
                    state.update { it.withoutPending(message).copy(notice = AssistantChatNotice.Failure(result.failure)) }
                    if (result.failure == AssistantFailure.InsufficientRole) onInsufficientRole()
                }
            }
        }
    }

    /** «Reintentar» envía de nuevo lo que hay en el campo (la pregunta que volvió tras el fallo). */
    fun retry() = send()

    fun consumeNotice() = state.update { it.copy(notice = null) }

    /** Quita la pregunta que no se respondió y la devuelve al campo. */
    private fun AssistantChatUiState.withoutPending(message: ChatMessage.User) =
        copy(messages = messages - message, input = message.text, pending = null)

    private fun turnOf(message: ChatMessage): AssistantTurn = when (message) {
        is ChatMessage.User -> AssistantTurn(AssistantRole.USER, message.text)
        is ChatMessage.Assistant -> AssistantTurn(AssistantRole.ASSISTANT, message.answer.answer)
    }

    private fun refreshUsage() {
        viewModelScope.launch {
            val result = aiSuggestions.refreshUsage(familyId)
            usageFailed = result is AiSuggestionResult.Failure
            if (usageFailed) state.update { it.copy(usage = usageStateOf(aiSuggestions.usage.first())) }
        }
    }

    private fun usageStateOf(usage: AiUsage?): AiUsageState = when {
        usage != null -> AiUsageState.Known(usage)
        usageFailed -> AiUsageState.Unknown
        else -> AiUsageState.Loading
    }
}
