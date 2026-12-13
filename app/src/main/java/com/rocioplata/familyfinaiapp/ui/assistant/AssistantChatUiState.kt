package com.rocioplata.familyfinaiapp.ui.assistant

import com.rocioplata.familyfinaiapp.domain.ai.AiReview
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.ui.ai.AiUsageState
import com.rocioplata.familyfinaiapp.ui.ai.isExhausted

/** Un mensaje de la conversación; [id] es estable para la lista. */
sealed interface ChatMessage {
    val id: Long

    data class User(override val id: Long, val text: String) : ChatMessage {
        override fun toString(): String = "User(id=$id, length=${text.length})"
    }

    data class Assistant(override val id: Long, val answer: AssistantAnswer) : ChatMessage
}

/** Avisos de una sola vez del chat. */
sealed interface AssistantChatNotice {
    /** La pregunta no se respondió y volvió al campo; [canRetry] ofrece «Reintentar» (red o servicio). */
    data class Failure(val failure: AssistantFailure) : AssistantChatNotice {
        val canRetry: Boolean
            get() = failure == AssistantFailure.Network || failure == AssistantFailure.ProviderUnavailable
    }

    /** Se añadió lo dictado al campo (RF-14). */
    data object DictationAdded : AssistantChatNotice

    /** El servicio de voz no reconoció nada; el campo no cambió. */
    data object DictationFailed : AssistantChatNotice
}

/**
 * Chat del Asistente (RF-05 a RF-14). [pending] es la pregunta en curso: está en [messages] como último mensaje de la
 * persona y el campo queda vacío y deshabilitado hasta la respuesta.
 */
data class AssistantChatUiState(
    val messages: List<ChatMessage> = emptyList(),
    val input: String = "",
    val pending: String? = null,
    val usage: AiUsageState = AiUsageState.Loading,
    val notice: AssistantChatNotice? = null,
) {
    val length: Int get() = input.length
    val isTooLong: Boolean get() = input.trim().length > AiReview.MAX_TEXT_LENGTH
    val isWaiting: Boolean get() = pending != null
    val canSend: Boolean get() = AiReview.isValidText(input) && pending == null && !usage.isExhausted

    /** Dictar no gasta cuota; solo se bloquea con una pregunta en curso (RF-14). */
    val canDictate: Boolean get() = pending == null

    override fun toString(): String =
        "AssistantChatUiState(messages=${messages.size}, length=$length, waiting=$isWaiting, usage=$usage, notice=$notice)"
}
