package com.rocioplata.familyfinaiapp.data.ai

import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.UsageMark
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.session.SessionFailure
import com.rocioplata.familyfinaiapp.session.SessionProvider
import com.rocioplata.familyfinaiapp.session.SessionUnavailableException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant
import java.util.concurrent.atomic.AtomicInteger

/**
 * Cuota y pendientes solo en memoria (la SPEC no guarda nada de la IA en disco). Las pendientes de cada familia son
 * la última lista del backend más las sugerencias creadas después; se quitan las confirmadas, descartadas y las que
 * ya no están. Una respuesta que llega después de [clear] (fin de la sesión) se descarta: no hay candado porque no hay
 * disco, basta con una época.
 */
class AiSuggestionsRepositoryImpl(
    private val remote: AiSuggestionsRemoteDataSource,
    private val movements: MovementsRepository,
    private val sessionProvider: SessionProvider,
    private val connectivity: ConnectivityObserver,
) : AiSuggestionsRepository {
    private val usageState = MutableStateFlow<AiUsage?>(null)
    private val pendingState = MutableStateFlow<Map<String, List<AiSuggestion>>>(emptyMap())
    private val epoch = AtomicInteger()

    override val usage: Flow<AiUsage?> = usageState

    override fun pending(familyId: String): Flow<List<AiSuggestion>?> =
        pendingState.map { it[familyId] }.distinctUntilChanged()

    override suspend fun refreshUsage(familyId: String): AiSuggestionResult<AiUsage> = online { started ->
        remote.usage(familyId).also { result ->
            if (result is AiSuggestionResult.Success && started == epoch.get()) usageState.value = result.value
        }
    }

    override suspend fun refreshPending(familyId: String): AiSuggestionResult<Unit> = online { started ->
        when (val result = remote.pending(familyId)) {
            is AiSuggestionResult.Failure -> result
            is AiSuggestionResult.Success -> {
                if (started == epoch.get()) pendingState.update { it + (familyId to result.value) }
                AiSuggestionResult.Success(Unit)
            }
        }
    }

    override suspend fun suggest(
        familyId: String,
        text: String,
        supportsTransfers: Boolean,
    ): AiSuggestionResult<AiSuggestion> =
        online { started -> recordSuggestion(familyId, started, remote.suggest(familyId, text, supportsTransfers)) }

    override suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> =
        online { started -> recordSuggestion(familyId, started, remote.suggestFromReceipt(familyId, image)) }

    /** Una sugerencia nueva pasa a las pendientes y actualiza la cuota; un 429 la deja agotada. */
    private suspend fun recordSuggestion(
        familyId: String,
        started: Int,
        result: AiSuggestionResult<AiSuggestion>,
    ): AiSuggestionResult<AiSuggestion> {
        if (started != epoch.get()) return result
        when (result) {
            is AiSuggestionResult.Success -> {
                // Solo se añade a una lista ya cargada: una lista parcial haría creer que no hay más.
                pendingState.update { all ->
                    val current = all[familyId] ?: return@update all
                    all + (familyId to current.filterNot { it.id == result.value.id } + result.value)
                }
                refreshUsage(familyId)
            }
            is AiSuggestionResult.Failure -> (result.failure as? AiSuggestionFailure.UsageLimit)?.let {
                markExhausted(familyId, it.resetsAt)
            }
        }
        return result
    }

    override suspend fun confirm(
        familyId: String,
        suggestionId: String,
        movement: NewMovement,
    ): AiSuggestionResult<Movement> = online { started ->
        val userId = when (val session = userId()) {
            is AiSuggestionResult.Failure -> return@online session
            is AiSuggestionResult.Success -> session.value
        }
        val result = remote.confirm(familyId, suggestionId, movement, userId)
        if (started != epoch.get()) return@online result
        when (result) {
            is AiSuggestionResult.Success -> {
                removePending(familyId, suggestionId)
                movements.recordCreated(familyId, result.value)
            }
            is AiSuggestionResult.Failure -> if (result.failure == AiSuggestionFailure.Gone) {
                removePending(familyId, suggestionId)
            }
        }
        result
    }

    override suspend fun confirmTransfer(familyId: String, transfer: NewTransfer): AiSuggestionResult<Transfer> =
        online { started ->
            val mark = movements.changeMark()
            val result = remote.confirmTransfer(familyId, transfer)
            if (started != epoch.get()) return@online result
            when (result) {
                is AiSuggestionResult.Success -> {
                    removePending(familyId, transfer.id)
                    // Al repetir una ya confirmada, el backend devuelve la de entonces: su otra familia manda.
                    val counterpartId = result.value.own.transfer?.counterpartFamilyId ?: transfer.counterpartFamilyId
                    val parts = mapOf(familyId to result.value.own, counterpartId to result.value.counterpart)
                    movements.applyExternal(parts, mark)
                }
                is AiSuggestionResult.Failure -> if (result.failure == AiSuggestionFailure.Gone) {
                    removePending(familyId, transfer.id)
                }
            }
            result
        }

    override suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit> =
        online { started ->
            val result = remote.discard(familyId, suggestionId)
            val gone = result is AiSuggestionResult.Success ||
                (result as AiSuggestionResult.Failure).failure == AiSuggestionFailure.Gone
            if (gone && started == epoch.get()) removePending(familyId, suggestionId)
            result
        }

    override fun usageMark(): UsageMark = UsageMark(epoch.get())

    override fun updateUsage(usage: AiUsage, mark: UsageMark) {
        if (mark.epoch == epoch.get()) usageState.value = usage
    }

    override suspend fun markUsageExhausted(familyId: String, resetsAt: Instant?, mark: UsageMark) {
        if (mark.epoch == epoch.get()) markExhausted(familyId, resetsAt)
    }

    override suspend fun clear() {
        epoch.incrementAndGet()
        usageState.value = null
        pendingState.value = emptyMap()
    }

    /** Sin conexión no se llama al backend; [block] recibe la época al empezar. */
    private suspend inline fun <T> online(
        block: (started: Int) -> AiSuggestionResult<T>,
    ): AiSuggestionResult<T> {
        if (!connectivity.isOnline.first()) return AiSuggestionResult.Failure(AiSuggestionFailure.Offline)
        return block(epoch.get())
    }

    /** Un 429 deja la cuota agotada sin esperar otra consulta; si aún no se conocía, se consulta. */
    private suspend fun markExhausted(familyId: String, resetsAt: Instant?) {
        val current = usageState.value ?: run {
            refreshUsage(familyId)
            return
        }
        usageState.value = current.copy(
            used = current.limit,
            remaining = 0,
            resetsAt = resetsAt ?: current.resetsAt,
        )
    }

    private fun removePending(familyId: String, suggestionId: String) = pendingState.update { all ->
        val current = all[familyId] ?: return@update all
        all + (familyId to current.filterNot { it.id == suggestionId })
    }

    private suspend fun userId(): AiSuggestionResult<String> = try {
        AiSuggestionResult.Success(sessionProvider.current().userId)
    } catch (e: SessionUnavailableException) {
        AiSuggestionResult.Failure(
            when (e.failure) {
                SessionFailure.NOT_SIGNED_IN -> AiSuggestionFailure.Unauthorized
                SessionFailure.UNKNOWN -> AiSuggestionFailure.Unknown
            },
        )
    }
}
