package com.rocioplata.familyfinaiapp.domain.ai

import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import java.time.Instant

sealed interface AiSuggestionFailure {
    /** No hay conexión; se devuelve sin llamar al backend. */
    data object Offline : AiSuggestionFailure
    data object Network : AiSuggestionFailure

    /** La IA no encontró un movimiento en el texto. */
    data object Unparseable : AiSuggestionFailure

    /** Se agotó la cuota del día; vuelve a estar disponible en [resetsAt] (nulo si el backend no lo informa). */
    data class UsageLimit(val resetsAt: Instant?) : AiSuggestionFailure

    /** La IA no encontró un total legible en el recibo (017). */
    data object UnreadableReceipt : AiSuggestionFailure

    /** El backend rechazó la imagen por su formato o su tamaño (017). */
    data object UnsupportedImage : AiSuggestionFailure

    /** No se pudo abrir o preparar la imagen en el dispositivo; no se envió nada (017). */
    data object UnreadableImage : AiSuggestionFailure

    /** El servicio de IA no está disponible; se puede reintentar. */
    data object ProviderUnavailable : AiSuggestionFailure

    /** La sugerencia ya no se puede usar: venció, se descartó, ya se confirmó o no existe. */
    data object Gone : AiSuggestionFailure

    /** Se intentó confirmar sin categoría. */
    data object CategoryRequired : AiSuggestionFailure

    /** Un fallo al crear el movimiento que ya traduce el alta de movimientos (medio, categoría, moneda, rol…). */
    data class Movement(val failure: MovementFailure) : AiSuggestionFailure

    /** Un fallo al confirmar como transferencia que ya traduce su alta (021). */
    data class Transfer(val failure: TransferFailure) : AiSuggestionFailure
    data object InvalidData : AiSuggestionFailure
    data object Unauthorized : AiSuggestionFailure
    data object Unknown : AiSuggestionFailure
}

/** Resultado de una operación: los fallos de red o de servidor nunca se lanzan. */
sealed interface AiSuggestionResult<out T> {
    data class Success<out T>(val value: T) : AiSuggestionResult<T>
    data class Failure(val failure: AiSuggestionFailure) : AiSuggestionResult<Nothing>
}
