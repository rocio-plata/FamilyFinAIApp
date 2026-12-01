package com.rocioplata.familyfinaiapp.domain.profile

sealed interface ProfileFailure {
    /** No hay conexión; se devuelve sin llamar al backend (RF-08 de la 011). */
    data object Offline : ProfileFailure
    data object Network : ProfileFailure

    /** El backend rechazó el nombre visible (vacío o de más de 60 caracteres). */
    data object InvalidDisplayName : ProfileFailure

    /** La contraseña actual no coincide (RF-06 de la 011). */
    data object WrongCurrentPassword : ProfileFailure

    /** La nueva contraseña no cumple el mínimo del backend. */
    data object WeakPassword : ProfileFailure

    /** Espera excesiva, respuesta inesperada o usuario inexistente (BG-04 de la 011). */
    data object Unknown : ProfileFailure
}

/** Resultado de una operación: los fallos de red o de servidor nunca se lanzan. */
sealed interface ProfileResult<out T> {
    data class Success<out T>(val value: T) : ProfileResult<T>
    data class Failure(val failure: ProfileFailure) : ProfileResult<Nothing>
}
