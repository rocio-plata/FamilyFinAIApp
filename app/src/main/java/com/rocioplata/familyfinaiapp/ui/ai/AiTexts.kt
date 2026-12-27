package com.rocioplata.familyfinaiapp.ui.ai

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Mensaje de cada fallo al sugerir o descartar (RF-02, RF-03, RF-10). */
@StringRes
fun AiSuggestionFailure.messageRes(): Int = when (this) {
    AiSuggestionFailure.Offline -> R.string.ai_error_offline
    AiSuggestionFailure.Network -> R.string.ai_error_network
    AiSuggestionFailure.Unparseable -> R.string.ai_error_unparseable
    is AiSuggestionFailure.UsageLimit -> R.string.ai_error_usage_limit
    AiSuggestionFailure.ProviderUnavailable -> R.string.ai_error_provider
    AiSuggestionFailure.UnreadableReceipt -> R.string.ai_error_unreadable_receipt
    AiSuggestionFailure.UnsupportedImage -> R.string.ai_error_unsupported_image
    AiSuggestionFailure.UnreadableImage -> R.string.ai_error_unreadable_image
    AiSuggestionFailure.Gone -> R.string.ai_notice_gone
    is AiSuggestionFailure.Movement ->
        if (failure == MovementFailure.NotAllowed) R.string.ai_error_not_allowed else R.string.ai_error_generic
    // Un fallo de transferencia solo se da al confirmar, y lo muestra su formulario.
    is AiSuggestionFailure.Transfer,
    AiSuggestionFailure.CategoryRequired, AiSuggestionFailure.InvalidData, AiSuggestionFailure.Unauthorized,
    AiSuggestionFailure.Unknown,
    -> R.string.ai_error_generic
}

@StringRes
fun AiTextNotice.messageRes(): Int = when (this) {
    is AiTextNotice.Failure -> failure.messageRes()
    AiTextNotice.Discarded -> R.string.ai_notice_discarded
    AiTextNotice.Gone -> R.string.ai_notice_gone
    AiTextNotice.DictationAdded -> R.string.ai_notice_dictation_added
    AiTextNotice.DictationFailed -> R.string.ai_notice_dictation_failed
}

/**
 * Restantes y renovación de la cuota (RF-03); con la cuota agotada, el motivo de que «Sugerir» no esté disponible. El chat
 * del Asistente (018) pasa sus propios plurales, porque la misma cuota cuenta preguntas y sugerencias.
 */
@Composable
fun usageText(
    usage: AiUsageState,
    @PluralsRes remainingRes: Int = R.plurals.ai_usage_remaining,
    @PluralsRes exhaustedRes: Int = R.plurals.ai_usage_exhausted,
): String = when (usage) {
    AiUsageState.Loading -> stringResource(R.string.ai_usage_loading)
    AiUsageState.Unknown -> stringResource(R.string.ai_usage_unknown)
    is AiUsageState.Known -> {
        val quota = usage.usage
        val count = if (quota.isExhausted) {
            pluralStringResource(exhaustedRes, quota.limit, quota.limit)
        } else {
            pluralStringResource(remainingRes, quota.remaining, quota.remaining, quota.limit)
        }
        "$count ${resetsText(quota)}"
    }
}

@Composable
private fun resetsText(usage: AiUsage): String {
    val zone = ZoneId.systemDefault()
    val locale = Locale.getDefault()
    val at = usage.resetsAt.atZone(zone)
    val time = beforeFinalPeriod(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).format(at))
    return when (resetDay(usage.resetsAt, LocalDate.now(zone), zone)) {
        ResetDay.TODAY -> stringResource(R.string.ai_usage_resets_today, time)
        ResetDay.TOMORROW -> stringResource(R.string.ai_usage_resets_tomorrow, time)
        ResetDay.LATER -> stringResource(
            R.string.ai_usage_resets_on,
            beforeFinalPeriod(
                DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(locale).format(at),
            ),
        )
    }
}

/**
 * Una hora o fecha que va al final de una frase con su propio punto: en español termina en «a. m.» o «p. m.», y el
 * punto de la abreviatura y el de la frase son uno solo («a las 12:00 a. m.», no «a. m..»).
 */
fun beforeFinalPeriod(formatted: String): String = formatted.removeSuffix(".")

enum class ResetDay { TODAY, TOMORROW, LATER }

/** El día de la renovación respecto de hoy, en la zona del dispositivo (el backend la fija en la suya, BG-08). */
fun resetDay(resetsAt: Instant, today: LocalDate, zone: ZoneId): ResetDay = when (resetsAt.atZone(zone).toLocalDate()) {
    today -> ResetDay.TODAY
    today.plusDays(1) -> ResetDay.TOMORROW
    else -> ResetDay.LATER
}

/** Cuánto le queda a una sugerencia para vencer (RF-09): horas completas o, en la última hora, minutos (al menos 1). */
sealed interface Remaining {
    data class Hours(val hours: Int) : Remaining

    data class Minutes(val minutes: Int) : Remaining
}

fun remainingUntil(expiresAt: Instant, now: Instant): Remaining {
    val minutes = java.time.Duration.between(now, expiresAt).toMinutes().coerceAtLeast(1)
    return if (minutes >= 60) Remaining.Hours((minutes / 60).toInt()) else Remaining.Minutes(minutes.toInt())
}

@Composable
fun remainingText(expiresAt: Instant, now: Instant): String = when (val remaining = remainingUntil(expiresAt, now)) {
    is Remaining.Hours -> pluralStringResource(R.plurals.ai_tab_expires_hours, remaining.hours, remaining.hours)
    is Remaining.Minutes -> pluralStringResource(R.plurals.ai_tab_expires_minutes, remaining.minutes, remaining.minutes)
}

@StringRes
fun AiTabNotice.messageRes(): Int = when (this) {
    AiTabNotice.Discarded -> R.string.ai_notice_discarded
    AiTabNotice.Gone -> R.string.ai_notice_gone
    is AiTabNotice.Failure -> failure.messageRes()
}
