package com.rocioplata.familyfinaiapp.ui.assistant

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFact
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.ui.dashboard.formatPercent
import com.rocioplata.familyfinaiapp.ui.movements.formatted

/** Las 4 preguntas de ejemplo fijas del chat vacío (RF-11), en su orden. */
val AssistantExamples: List<Int> = listOf(
    R.string.assistant_example_month,
    R.string.assistant_example_category,
    R.string.assistant_example_budgets,
    R.string.assistant_example_savings,
)

@StringRes
fun AssistantChatNotice.messageRes(): Int = when (this) {
    is AssistantChatNotice.Failure -> failure.messageRes()
    AssistantChatNotice.DictationAdded -> R.string.ai_notice_dictation_added
    AssistantChatNotice.DictationFailed -> R.string.ai_notice_dictation_failed
}

@StringRes
fun AssistantFailure.messageRes(): Int = when (this) {
    AssistantFailure.Offline -> R.string.assistant_error_offline
    AssistantFailure.Network -> R.string.ai_error_network
    AssistantFailure.ProviderUnavailable -> R.string.assistant_error_provider
    is AssistantFailure.UsageLimit -> R.string.assistant_error_usage_limit
    AssistantFailure.InsufficientRole -> R.string.ai_error_not_allowed
    AssistantFailure.InvalidQuestion, AssistantFailure.Unauthorized, AssistantFailure.InvalidData,
    AssistantFailure.Unknown,
    -> R.string.ai_error_generic
}

/**
 * Valor de una cifra (RF-07), con el formato de la app: el monto, «de» el límite si es un presupuesto, y el porcentaje
 * con un decimal como máximo y su signo si viene con él: «$285.000 de $300.000 · 95 %», «$40.000 · −12,3 %».
 */
@Composable
fun factValueText(fact: AssistantFact): String {
    val amount = fact.amount.formatted()
    val money = fact.limit?.let { stringResource(R.string.assistant_fact_amount_of_limit, amount, it.formatted()) } ?: amount
    val percentage = fact.percentage?.let { value ->
        val magnitude = formatPercent(value.abs())
        if (value.signum() < 0) "−$magnitude" else magnitude
    }
    return listOfNotNull(money, percentage).joinToString(" · ")
}
