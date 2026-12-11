package com.rocioplata.familyfinaiapp.domain.ai

import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import kotlinx.coroutines.flow.Flow

/**
 * Sugerencias de movimientos a partir de texto (015) o de la foto de un recibo (017). Nada se guarda en disco: la cuota y las pendientes viven en
 * memoria y siempre salen del backend. Sin conexión, todo devuelve [AiSuggestionFailure.Offline] sin llamar.
 */
interface AiSuggestionsRepository {
    /** La última cuota conocida de la persona; nula mientras no se haya consultado. */
    val usage: Flow<AiUsage?>

    /** Pendientes de la persona en [familyId], tal como las dio el backend más las creadas después; nula sin datos. */
    fun pending(familyId: String): Flow<List<AiSuggestion>?>

    suspend fun refreshUsage(familyId: String): AiSuggestionResult<AiUsage>

    suspend fun refreshPending(familyId: String): AiSuggestionResult<Unit>

    /** Pide una sugerencia para [text] (RF-02); si sale bien, se añade a las pendientes y se actualiza la cuota. */
    suspend fun suggest(familyId: String, text: String): AiSuggestionResult<AiSuggestion>

    /** Pide una sugerencia de gasto a partir de la foto de un recibo ya preparada (RF-02 de la 017); igual que [suggest]. */
    suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion>

    /**
     * Crea el movimiento con los valores revisados (RF-07). Es idempotente en el backend: reintentar tras un fallo de
     * red devuelve el mismo movimiento. Si sale bien, la sugerencia deja de estar pendiente.
     */
    suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement): AiSuggestionResult<Movement>

    /** Descarta la sugerencia (RF-10); si ya no existe ([AiSuggestionFailure.Gone]) también deja de estar pendiente. */
    suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit>

    /** Olvida la cuota y las pendientes al terminar la sesión. */
    suspend fun clear()
}
