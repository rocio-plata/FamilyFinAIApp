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
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock

/**
 * Pestaña «IA» de [familyId]: la cuota y las sugerencias pendientes (RF-01, RF-03, RF-09). Lee los mismos flujos en memoria
 * que «Escribir con IA», así que lo que pasa en una revisión se ve al volver sin recargar. Recarga al iniciar, en `ON_START`
 * y al recuperar la conexión. Descartar pide confirmación y admite una sola operación a la vez (`busyId`, fijado antes de
 * lanzar la corrutina).
 */
class AiTabViewModel(
    private val repository: AiSuggestionsRepository,
    private val familyId: String,
    connectivity: ConnectivityObserver,
    private val onInsufficientRole: () -> Unit = {},
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {
    private data class Local(
        val usageFailed: Boolean = false,
        val pendingFailure: AiSuggestionFailure? = null,
        val busyId: String? = null,
        val confirmingDiscard: AiSuggestion? = null,
        val notice: AiTabNotice? = null,
    )

    private val local = MutableStateFlow(Local())
    private var refreshJob: Job? = null

    val uiState: StateFlow<AiTabUiState> =
        combine(repository.usage, repository.pending(familyId), local) { usage, pending, l -> stateOf(usage, pending, l) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, AiTabUiState())

    init {
        refresh()
        viewModelScope.launch {
            // La primera emisión es el estado de partida: solo se recarga al recuperar la conexión.
            connectivity.isOnline.drop(1).filter { it }.collect { refresh() }
        }
    }

    /** Al volver a primer plano: la cuota y las pendientes pueden haber cambiado (otra sesión, el paso del día). */
    fun onStart() = refresh()

    fun retry() = refresh()

    fun requestDiscard(suggestion: AiSuggestion) = local.update {
        if (it.busyId != null) it else it.copy(confirmingDiscard = suggestion)
    }

    fun dismissDiscard() = local.update { it.copy(confirmingDiscard = null) }

    fun confirmDiscard() {
        val current = local.value
        val suggestion = current.confirmingDiscard ?: return
        if (current.busyId != null) return
        if (!local.compareAndSet(current, current.copy(confirmingDiscard = null, busyId = suggestion.id, notice = null))) {
            return
        }
        viewModelScope.launch {
            val result = try {
                repository.discard(familyId, suggestion.id)
            } finally {
                local.update { it.copy(busyId = null) }
            }
            val notice = when (result) {
                is AiSuggestionResult.Success -> AiTabNotice.Discarded
                is AiSuggestionResult.Failure -> when (result.failure) {
                    AiSuggestionFailure.Gone -> AiTabNotice.Gone
                    else -> AiTabNotice.Failure(result.failure)
                }
            }
            local.update { it.copy(notice = notice) }
            if (result is AiSuggestionResult.Failure &&
                result.failure == AiSuggestionFailure.Movement(MovementFailure.NotAllowed)
            ) {
                onInsufficientRole()
            }
        }
    }

    fun consumeNotice() = local.update { it.copy(notice = null) }

    private fun refresh() {
        if (refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            val usage = launch {
                val result = repository.refreshUsage(familyId)
                local.update { it.copy(usageFailed = result is AiSuggestionResult.Failure) }
            }
            val result = repository.refreshPending(familyId)
            local.update { it.copy(pendingFailure = (result as? AiSuggestionResult.Failure)?.failure) }
            usage.join()
        }
    }

    private fun stateOf(usage: AiUsage?, pending: List<AiSuggestion>?, l: Local) = AiTabUiState(
        usage = when {
            usage != null -> AiUsageState.Known(usage)
            l.usageFailed -> AiUsageState.Unknown
            else -> AiUsageState.Loading
        },
        pending = when {
            pending != null -> AiReview.visiblePending(pending, clock.instant()).let {
                if (it.isEmpty()) AiPendingState.Empty else AiPendingState.Content(it)
            }
            l.pendingFailure != null -> AiPendingState.Error(l.pendingFailure)
            else -> AiPendingState.Loading
        },
        busyId = l.busyId,
        confirmingDiscard = l.confirmingDiscard,
        notice = l.notice,
    )
}
