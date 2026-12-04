package com.rocioplata.familyfinaiapp.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingFlat
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.reports.ComparisonStatus
import com.rocioplata.familyfinaiapp.domain.reports.ReportComparison
import com.rocioplata.familyfinaiapp.ui.common.MonthSelector
import com.rocioplata.familyfinaiapp.ui.dashboard.formatPercent
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatShortMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.movements.formattedSigned
import com.rocioplata.familyfinaiapp.ui.theme.ExpenseStrong
import com.rocioplata.familyfinaiapp.ui.theme.IncomeStrong
import java.time.YearMonth
import kotlin.math.abs

/** Selector del mes comparado (RF-06) y, debajo, qué se está comparando o por qué no se puede. */
@Composable
internal fun ComparedMonth(
    state: ReportsUiState,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            text = stringResource(R.string.reports_compare_title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        MonthSelector(
            month = state.comparedMonth,
            canGoNext = state.canGoNextCompared,
            isCurrentMonth = false,
            onPreviousMonth = onPrevious,
            onNextMonth = onNext,
            onCurrentMonth = null,
            tagPrefix = "reports_compare",
            previousDescription = R.string.reports_compare_previous,
            nextDescription = R.string.reports_compare_next,
        )
        val content = state.content as? ReportsContentState.Content ?: return@Column
        val month = formatMonth(state.comparedMonth)
        when (val comparison = content.report.comparison) {
            is ComparisonStatus.Available -> comparison.lastDay?.let {
                Notice(stringResource(R.string.reports_compare_up_to_day, it), "reports_compare_up_to_day")
            }
            ComparisonStatus.NoData -> if (content.isComparisonLoading) {
                Notice(stringResource(R.string.reports_compare_loading, month), "reports_compare_loading")
            } else {
                Notice(stringResource(R.string.reports_compare_no_data, month), "reports_compare_no_data")
                TextButton(onClick = onRetry, modifier = Modifier.testTag("reports_compare_retry")) {
                    Text(stringResource(R.string.reports_retry))
                }
            }
            ComparisonStatus.OtherCurrency ->
                Notice(stringResource(R.string.reports_compare_other_currency, month), "reports_compare_currency")
        }
    }
}

@Composable
private fun Notice(text: String, tag: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp).testTag(tag),
    )
}

/**
 * Los dos montos comparados y el cambio. El color es el de Inicio (favorable, desfavorable o neutro) y la dirección va
 * además escrita, así que nada depende solo del color. Es texto visible: se lee junto al resto de la fila.
 */
@Composable
internal fun ComparisonLines(comparison: ReportComparison, comparedMonth: YearMonth, tag: String) {
    val month = formatShortMonth(comparedMonth)
    Column(
        modifier = Modifier.padding(top = 4.dp).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(
                R.string.reports_compare_amounts,
                comparison.current.formatted(),
                comparison.compared.formatted(),
                month,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val fill = when (comparison.outcome) {
            ChangeOutcome.FAVORABLE -> IncomeStrong
            ChangeOutcome.UNFAVORABLE -> ExpenseStrong
            ChangeOutcome.NEUTRAL -> MaterialTheme.colorScheme.surfaceContainerHigh
        }
        val onFill =
            if (comparison.outcome == ChangeOutcome.NEUTRAL) MaterialTheme.colorScheme.onSurfaceVariant else Color.White
        val icon = when (comparison.direction) {
            ChangeDirection.UP -> Icons.AutoMirrored.Filled.TrendingUp
            ChangeDirection.DOWN -> Icons.AutoMirrored.Filled.TrendingDown
            ChangeDirection.UNCHANGED -> Icons.AutoMirrored.Filled.TrendingFlat
        }
        Surface(shape = RoundedCornerShape(16.dp), color = fill) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = onFill, modifier = Modifier.size(16.dp))
                Text(
                    text = changeText(comparison, month),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = onFill,
                )
            }
        }
    }
}

@Composable
private fun changeText(comparison: ReportComparison, month: String): String {
    val difference = comparison.difference.amountMinor
    val magnitude = Money(abs(difference), comparison.difference.currency).formatted()
    val variation = comparison.variation
    return when {
        difference == 0L && comparison.current.amountMinor == 0L ->
            stringResource(R.string.reports_compare_both_empty)
        difference == 0L -> stringResource(R.string.reports_compare_unchanged)
        // Con base cero solo puede haber subido.
        variation == null -> stringResource(R.string.reports_compare_new, magnitude, month)
        // Cambió, pero el porcentaje redondea a cero.
        variation.direction == ChangeDirection.UNCHANGED -> stringResource(
            R.string.reports_compare_almost_unchanged,
            comparison.difference.formattedSigned(),
            formatPercent(variation.percent.abs()),
        )
        difference > 0 ->
            stringResource(R.string.reports_compare_up, magnitude, formatPercent(variation.percent.abs()))
        else -> stringResource(R.string.reports_compare_down, magnitude, formatPercent(variation.percent.abs()))
    }
}
