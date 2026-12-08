package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure

/** Las sugerencias pendientes de la persona en la familia activa (RF-09). */
sealed interface AiPendingState {
    data object Loading : AiPendingState

    /** Sin pendientes: la pestaña invita a usar el «+». */
    data object Empty : AiPendingState

    /** Sin vencidas y por `expiresAt` descendente. */
    data class Content(val suggestions: List<AiSuggestion>) : AiPendingState

    /** No se pudieron descargar y no hay lista anterior: «Reintentar». */
    data class Error(val failure: AiSuggestionFailure) : AiPendingState
}

/** Avisos de una sola vez de la pestaña «IA». */
sealed interface AiTabNotice {
    data object Discarded : AiTabNotice

    /** Al descartar, la sugerencia ya no estaba (vencida o resuelta en otro sitio): sale de la lista. */
    data object Gone : AiTabNotice

    data class Failure(val failure: AiSuggestionFailure) : AiTabNotice
}

/** Estado de la pestaña «IA» (RF-01, RF-03, RF-09). */
data class AiTabUiState(
    val usage: AiUsageState = AiUsageState.Loading,
    val pending: AiPendingState = AiPendingState.Loading,
    /** Sugerencia que se está descartando: una sola operación a la vez. */
    val busyId: String? = null,
    /** Sugerencia cuyo descarte se pide confirmar. */
    val confirmingDiscard: AiSuggestion? = null,
    val notice: AiTabNotice? = null,
)
