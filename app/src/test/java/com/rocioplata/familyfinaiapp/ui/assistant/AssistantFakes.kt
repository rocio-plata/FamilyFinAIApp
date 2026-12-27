package com.rocioplata.familyfinaiapp.ui.assistant

import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.UsageMark
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantRepository
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantTurn
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import java.time.Instant
import java.time.LocalDate

/** Una pregunta recibida por [FakeAssistant]. */
data class AskedQuestion(val familyId: String, val question: String, val today: LocalDate, val history: List<AssistantTurn>)

class FakeAssistant : AssistantRepository {
    val asked = mutableListOf<AskedQuestion>()
    var gate: CompletableDeferred<Unit>? = null
    var result: (AskedQuestion) -> AssistantResult<AssistantAnswer> = { error("Sin respuesta configurada") }

    override suspend fun ask(
        familyId: String,
        question: String,
        today: LocalDate,
        history: List<AssistantTurn>,
    ): AssistantResult<AssistantAnswer> {
        val call = AskedQuestion(familyId, question, today, history)
        asked += call
        gate?.await()
        return result(call)
    }
}

/** Solo la cuota de la IA: el chat no usa las sugerencias. */
class FakeAiUsage(initial: AiUsage? = null) : AiSuggestionsRepository {
    val usageFlow = MutableStateFlow(initial)
    var refreshes = 0
    var refreshResult: () -> AiSuggestionResult<AiUsage> = {
        usageFlow.value?.let { AiSuggestionResult.Success(it) } ?: AiSuggestionResult.Failure(AiSuggestionFailure.Network)
    }

    override val usage: Flow<AiUsage?> = usageFlow
    override fun pending(familyId: String): Flow<List<AiSuggestion>?> = error("No se usa")
    override suspend fun refreshUsage(familyId: String): AiSuggestionResult<AiUsage> {
        refreshes++
        return refreshResult()
    }
    override suspend fun refreshPending(familyId: String): AiSuggestionResult<Unit> = error("No se usa")
    override suspend fun suggest(familyId: String, text: String, supportsTransfers: Boolean): AiSuggestionResult<AiSuggestion> = error("No se usa")
    override suspend fun confirmTransfer(familyId: String, transfer: NewTransfer): AiSuggestionResult<Transfer> = error("No se usa")
    override suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> =
        error("No se usa")
    override suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement):
        AiSuggestionResult<Movement> = error("No se usa")
    override suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit> = error("No se usa")
    override suspend fun clear() = Unit
    override fun usageMark() = UsageMark(0)
    override fun updateUsage(usage: AiUsage, mark: UsageMark) {
        usageFlow.value = usage
    }
    override suspend fun markUsageExhausted(familyId: String, resetsAt: Instant?, mark: UsageMark) {
        usageFlow.value = usageFlow.value?.let { it.copy(used = it.limit, remaining = 0, resetsAt = resetsAt ?: it.resetsAt) }
    }
}
