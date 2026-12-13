package com.rocioplata.familyfinaiapp.ui.proposals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.movements.CategoryChange
import com.rocioplata.familyfinaiapp.domain.movements.MovementChanges
import com.rocioplata.familyfinaiapp.domain.movements.MovementEditResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * «Mover» de una propuesta de ordenar categorías (RF-13 de la 019): los movimientos de un concepto que están fuera de
 * su categoría habitual, todos marcados. Al confirmar los pasa uno tras otro a la habitual con su etiqueta más usada
 * (solo cambia la categoría), con una sola operación a la vez; un fallo queda para «Reintentar».
 *
 * [onDone] recibe cuántos se movieron y cierra la revisión; [onClose] la cierra sin mover nada.
 */
class RecategorizeViewModel(
    private val movements: MovementsRepository,
    private val categories: CategoriesRepository,
    private val familyId: String,
    proposal: Proposal.Recategorize,
    private val onDone: (moved: Int) -> Unit,
    private val onClose: () -> Unit,
    private val onInsufficientRole: () -> Unit = {},
) : ViewModel() {
    private val change = CategoryChange(proposal.target.id, proposal.targetTagId)

    private val state = MutableStateFlow(
        RecategorizeUiState(
            title = proposal.title,
            target = proposal.target,
            rows = proposal.movements.map { RecategorizeRow(it, currentCategory = null) },
        ),
    )
    val uiState: StateFlow<RecategorizeUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            categories.categories(familyId).collect { data ->
                val list = data.categories ?: return@collect
                val byId = list.associateBy { it.id }
                state.update { current ->
                    current.copy(
                        rows = current.rows.map { it.copy(currentCategory = byId[it.movement.categoryId]) },
                        targetAvailable = byId[current.target.id]?.status == CategoryStatus.ACTIVE,
                    )
                }
            }
        }
    }

    fun onCheckedChange(movementId: String, checked: Boolean) {
        val current = state.value
        if (current.isMoving) return
        state.update { s ->
            s.copy(rows = s.rows.map { if (it.movement.id == movementId && !it.isSettled) it.copy(checked = checked) else it })
        }
    }

    fun move() {
        val start = state.value
        if (!start.canMove) {
            if (!start.isMoving && !start.targetAvailable) state.update { it.copy(notice = RecategorizeNotice.TargetUnavailable) }
            return
        }
        val ids = start.rows.filter { it.isPending }.map { it.movement.id }
        // El indicador se fija antes de lanzar la corrutina: un doble toque no envía dos veces.
        if (!state.compareAndSet(start, start.copy(isMoving = true, notice = null))) return
        viewModelScope.launch {
            try {
                moveInOrder(ids)
            } catch (e: CancellationException) {
                state.update { it.copy(isMoving = false) }
                throw e
            }
        }
    }

    /** Atrás: nada escrito que perder; lo ya movido se informa. */
    fun requestClose() {
        val current = state.value
        if (current.isMoving) return
        val moved = current.rows.count { it.result == MoveResult.Moved }
        if (moved > 0) onDone(moved) else onClose()
    }

    fun consumeNotice() = state.update { it.copy(notice = null) }

    private suspend fun moveInOrder(ids: List<String>) {
        for (id in ids) {
            val failure = when (val result = movements.editMovement(familyId, id, MovementChanges(category = change))) {
                MovementEditResult.Success -> null
                is MovementEditResult.Failure -> result.failure
                // Solo se cambia la categoría: no debería llegar, pero si llega es que no se movió.
                is MovementEditResult.Partial -> result.failure
            }
            val outcome = when (failure) {
                null -> MoveResult.Moved
                MovementFailure.NotFound -> MoveResult.Gone
                // Lo que afecta a todos detiene el resto.
                MovementFailure.Offline, MovementFailure.NotAllowed,
                MovementFailure.CategoryUnavailable, MovementFailure.TagUnavailable,
                -> {
                    stop(failure)
                    return
                }
                else -> MoveResult.Failed(failure)
            }
            state.update { s -> s.copy(rows = s.rows.map { if (it.movement.id == id) it.copy(result = outcome) else it }) }
        }
        state.update { it.copy(isMoving = false) }
        val current = state.value
        if (current.rows.none { it.result is MoveResult.Failed }) {
            val moved = current.rows.count { it.result == MoveResult.Moved }
            if (moved > 0) onDone(moved) else onClose()
        }
    }

    private fun stop(failure: MovementFailure) {
        val notice = when (failure) {
            MovementFailure.Offline -> RecategorizeNotice.Offline
            MovementFailure.CategoryUnavailable, MovementFailure.TagUnavailable -> RecategorizeNotice.TargetUnavailable
            else -> RecategorizeNotice.Failed(failure)
        }
        state.update { it.copy(isMoving = false, notice = notice) }
        if (failure == MovementFailure.NotAllowed) onInsufficientRole()
        if (notice == RecategorizeNotice.TargetUnavailable) {
            viewModelScope.launch { categories.refresh(familyId) }
        }
    }
}
