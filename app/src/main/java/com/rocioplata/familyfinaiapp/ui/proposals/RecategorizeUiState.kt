package com.rocioplata.familyfinaiapp.ui.proposals

import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure

/** Qué pasó con un movimiento al tocar «Mover» (RF-13). */
sealed interface MoveResult {
    data object Moved : MoveResult

    /** Ya no existe (otro miembro lo borró): no hay nada que mover. */
    data object Gone : MoveResult

    /** Se puede reintentar. */
    data class Failed(val failure: MovementFailure) : MoveResult
}

/** Un movimiento que está fuera de la categoría habitual de su concepto. */
data class RecategorizeRow(
    val movement: Movement,
    /** Su categoría actual; nula si ya no está en la lista de categorías. */
    val currentCategory: Category?,
    val checked: Boolean = true,
    val result: MoveResult? = null,
) {
    val isSettled: Boolean get() = result == MoveResult.Moved || result == MoveResult.Gone
    val isPending: Boolean get() = checked && !isSettled
}

sealed interface RecategorizeNotice {
    /** Sin conexión: no se movió nada más (CA-12). */
    data object Offline : RecategorizeNotice

    /** La categoría habitual (o su etiqueta) se archivó o se borró: no se movió nada más. */
    data object TargetUnavailable : RecategorizeNotice

    data class Failed(val failure: MovementFailure) : RecategorizeNotice
}

data class RecategorizeUiState(
    val title: String,
    val target: Category,
    val rows: List<RecategorizeRow>,
    /** La categoría habitual sigue activa según los datos vigentes; si no, no se puede mover. */
    val targetAvailable: Boolean = true,
    val isMoving: Boolean = false,
    val notice: RecategorizeNotice? = null,
) {
    val pendingCount: Int get() = rows.count { it.isPending }
    val isRetry: Boolean get() = rows.any { it.result is MoveResult.Failed }
    val canMove: Boolean get() = !isMoving && targetAvailable && pendingCount > 0
}
