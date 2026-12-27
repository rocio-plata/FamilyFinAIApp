package com.rocioplata.familyfinaiapp.domain.transfers

import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure

sealed interface TransferFailure {
    /** Ese id ya se registró con otros datos, tras un guardado cuya respuesta no llegó (DT-02). */
    data object AlreadyExists : TransferFailure

    /** La persona ya no pertenece a la otra familia (CA-19). */
    data object CounterpartNotAccessible : TransferFailure

    /** No pertenece a las dos familias, o las partes ya están separadas (RF-11, RF-12). */
    data object NotManageable : TransferFailure

    /** La transferencia ya no existe. */
    data object NotFound : TransferFailure

    /** Categoría, etiqueta, medio de pago o moneda no válidos en la familia de [side]. */
    data class Side(val side: TransferSide, val failure: MovementFailure) : TransferFailure

    /** Los demás fallos son los mismos que al cambiar un movimiento: sin conexión, red, fecha futura, sin acceso… */
    data class Movement(val failure: MovementFailure) : TransferFailure
}

/** Resultado de una operación: los fallos de red o de servidor nunca se lanzan. */
sealed interface TransferResult<out T> {
    data class Success<out T>(val value: T) : TransferResult<T>
    data class Failure(val failure: TransferFailure) : TransferResult<Nothing>
}
