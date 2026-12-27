package com.rocioplata.familyfinaiapp.domain.ai

import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import kotlinx.coroutines.flow.Flow
import java.time.Instant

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

    /**
     * Pide una sugerencia para [text] (RF-02); si sale bien, se añade a las pendientes y se actualiza la cuota. Con
     * [supportsTransfers] (la persona tiene otra familia) puede ser una transferencia entre familias (RF-13 de la 021).
     */
    suspend fun suggest(familyId: String, text: String, supportsTransfers: Boolean): AiSuggestionResult<AiSuggestion>

    /** Pide una sugerencia de gasto a partir de la foto de un recibo ya preparada (RF-02 de la 017); igual que [suggest]. */
    suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion>

    /**
     * Crea el movimiento con los valores revisados (RF-07). Es idempotente en el backend: reintentar tras un fallo de
     * red devuelve el mismo movimiento. Si sale bien, la sugerencia deja de estar pendiente.
     */
    suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement): AiSuggestionResult<Movement>

    /**
     * Confirma como transferencia entre familias la sugerencia cuyo id es el de [transfer] (021), se sugiriera así o no.
     * Es idempotente como [confirm]; si sale bien, las dos partes se aplican a los meses cargados.
     */
    suspend fun confirmTransfer(familyId: String, transfer: NewTransfer): AiSuggestionResult<Transfer>

    /** Descarta la sugerencia (RF-10); si ya no existe ([AiSuggestionFailure.Gone]) también deja de estar pendiente. */
    suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit>

    /**
     * Marca de la sesión en curso, para quien actualiza la cuota tras su propia llamada (el Asistente, 018): se toma
     * antes de llamar y [updateUsage] y [markUsageExhausted] descartan lo que llegue después de [clear].
     */
    fun usageMark(): UsageMark

    /** Fija la cuota que devolvió otra operación de IA que la comparte (RF-09 de la 018). */
    fun updateUsage(usage: AiUsage, mark: UsageMark)

    /** Deja la cuota agotada tras un 429 de otra operación que la comparte; si aún no se conocía, la consulta. */
    suspend fun markUsageExhausted(familyId: String, resetsAt: Instant?, mark: UsageMark)

    /** Olvida la cuota y las pendientes al terminar la sesión. */
    suspend fun clear()
}

/** Ver [AiSuggestionsRepository.usageMark]. */
@JvmInline
value class UsageMark(val epoch: Int)
