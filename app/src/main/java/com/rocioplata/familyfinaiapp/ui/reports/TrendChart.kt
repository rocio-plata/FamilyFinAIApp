package com.rocioplata.familyfinaiapp.ui.reports

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.reports.TrendPoint
import com.rocioplata.familyfinaiapp.domain.reports.TrendValue
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatShortMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatted

/** Sección del gráfico (RF-07): rango de 6 o 12 meses, las barras y, si faltan meses, «Reintentar». */
@Composable
internal fun TrendSection(
    trend: ReportTrend,
    range: TrendRange,
    onRangeSelected: (TrendRange) -> Unit,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 24.dp).testTag("reports_trend")) {
        Text(
            text = stringResource(R.string.reports_trend_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        ChoiceRow(
            title = stringResource(R.string.reports_trend_range),
            options = TrendRange.entries,
            selected = range,
            label = { pluralStringResource(R.plurals.reports_trend_months, it.months, it.months) },
            tag = { "reports_trend_range_${it.name}" },
            onSelected = onRangeSelected,
        )
        TrendBars(trend)
        if (trend.hasMissingMonths) {
            Text(
                text = stringResource(R.string.reports_trend_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp).testTag("reports_trend_missing"),
            )
            TextButton(onClick = onRetry, modifier = Modifier.testTag("reports_trend_retry")) {
                Text(stringResource(R.string.reports_retry))
            }
        }
    }
}

/**
 * Una columna por mes con su valor y su mes escritos, así que nada depende solo del dibujo; el lector de pantalla lee
 * cada columna como una frase. Si no caben se desplazan en horizontal, empezando por el mes más reciente.
 */
@Composable
private fun TrendBars(trend: ReportTrend) {
    val highest = trend.points.maxOfOrNull { (it.value as? TrendValue.Amount)?.amount?.amountMinor ?: 0L } ?: 0L
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            // Invertido: la posición inicial muestra el final, que es el mes elegido.
            .horizontalScroll(rememberScrollState(), reverseScrolling = true)
            .testTag("reports_trend_chart"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        // Arriba: valor y barra miden igual en todas, así las bases coinciden aunque una columna diga «Parcial».
        verticalAlignment = Alignment.Top,
    ) {
        trend.points.forEach { point ->
            TrendColumn(point, isLoading = point.month in trend.loadingMonths, highest = highest)
        }
    }
}

@Composable
private fun TrendColumn(point: TrendPoint, isLoading: Boolean, highest: Long) {
    val value = when (val value = point.value) {
        is TrendValue.Amount -> value.amount.formatted()
        TrendValue.OtherCurrency -> stringResource(R.string.reports_trend_other_currency)
        TrendValue.NoData ->
            stringResource(if (isLoading) R.string.reports_trend_loading else R.string.reports_trend_no_data)
    }
    val partial = stringResource(R.string.reports_trend_partial)
    val description = listOfNotNull(formatMonth(point.month), value, partial.takeIf { point.isPartial })
        .joinToString(", ")
    // Solo para el dibujo: la proporción no es un importe.
    val amount = (point.value as? TrendValue.Amount)?.amount?.amountMinor ?: 0L
    val fraction = if (highest > 0) amount.toFloat() / highest else 0f
    // El mes sin terminar se dibuja más tenue, además de decirlo.
    val color = MaterialTheme.colorScheme.primary.copy(alpha = if (point.isPartial) 0.5f else 1f)
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .widthIn(min = 64.dp)
            .testTag("reports_trend_month_${point.month}")
            .clearAndSetSemantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = MaterialTheme.typography.labelSmall)
        Canvas(Modifier.padding(vertical = 4.dp).width(32.dp).height(CHART_HEIGHT)) {
            val barHeight = size.height * fraction
            drawRoundRect(
                color = color,
                topLeft = Offset(0f, size.height - barHeight),
                size = Size(size.width, barHeight),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
            drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 2.dp.toPx())
        }
        Text(formatShortMonth(point.month), style = MaterialTheme.typography.labelMedium)
        if (point.isPartial) {
            Text(partial, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val CHART_HEIGHT = 120.dp
