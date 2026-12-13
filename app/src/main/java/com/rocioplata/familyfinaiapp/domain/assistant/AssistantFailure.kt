package com.rocioplata.familyfinaiapp.domain.assistant

import java.time.Instant

sealed interface AssistantFailure {
    /** No hay conexión; se devuelve sin llamar al backend. */
    data object Offline : AssistantFailure

    /** Fallo de red, incluida la espera agotada. */
    data object Network : AssistantFailure

    /** El servicio de IA no respondió a tiempo o respondió algo ilegible (503); se puede reintentar. */
    data object ProviderUnavailable : AssistantFailure

    /** Se agotó la cuota del día; vuelve a estar disponible en [resetsAt] (nulo si el backend no lo informa). */
    data class UsageLimit(val resetsAt: Instant?) : AssistantFailure

    /** El backend rechazó la pregunta o el historial (400); la app valida antes, así que no debería ocurrir. */
    data object InvalidQuestion : AssistantFailure

    /** La persona ya no es miembro de la familia o no tiene permiso (403). */
    data object InsufficientRole : AssistantFailure
    data object Unauthorized : AssistantFailure

    /** La respuesta no se pudo leer (cuerpo mal formado o una cifra inválida). */
    data object InvalidData : AssistantFailure
    data object Unknown : AssistantFailure
}

/** Resultado de una operación: los fallos de red o de servidor nunca se lanzan. */
sealed interface AssistantResult<out T> {
    data class Success<out T>(val value: T) : AssistantResult<T>
    data class Failure(val failure: AssistantFailure) : AssistantResult<Nothing>
}
