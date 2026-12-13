package com.rocioplata.familyfinaiapp.data.assistant

import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantRepository
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantTurn
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/**
 * Sin estado propio: no hay nada que vaciar al terminar la sesión. La cuota es la de [aiSuggestions], que descarta lo
 * que llegue después de que la sesión termine ([AiSuggestionsRepository.usageMark]).
 */
class AssistantRepositoryImpl(
    private val remote: AssistantRemoteDataSource,
    private val aiSuggestions: AiSuggestionsRepository,
    private val connectivity: ConnectivityObserver,
) : AssistantRepository {
    override suspend fun ask(
        familyId: String,
        question: String,
        today: LocalDate,
        history: List<AssistantTurn>,
    ): AssistantResult<AssistantAnswer> {
        if (!connectivity.isOnline.first()) return AssistantResult.Failure(AssistantFailure.Offline)
        val mark = aiSuggestions.usageMark()
        val result = remote.ask(familyId, question, today, history)
        when (result) {
            is AssistantResult.Success -> aiSuggestions.updateUsage(result.value.usage, mark)
            is AssistantResult.Failure -> (result.failure as? AssistantFailure.UsageLimit)?.let {
                aiSuggestions.markUsageExhausted(familyId, it.resetsAt, mark)
            }
        }
        return result
    }
}
