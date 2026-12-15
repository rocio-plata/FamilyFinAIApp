package com.rocioplata.familyfinaiapp.ui.reports

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.reports.ComparisonStatus
import com.rocioplata.familyfinaiapp.domain.reports.GroupKey
import com.rocioplata.familyfinaiapp.domain.reports.Report
import com.rocioplata.familyfinaiapp.domain.reports.ReportComparison
import com.rocioplata.familyfinaiapp.domain.reports.ReportGroup
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import com.rocioplata.familyfinaiapp.ui.common.MonthChangeDirection
import com.rocioplata.familyfinaiapp.ui.common.MonthSelector
import com.rocioplata.familyfinaiapp.ui.common.monthItem
import com.rocioplata.familyfinaiapp.ui.common.monthItems
import com.rocioplata.familyfinaiapp.ui.common.monthSwipe
import com.rocioplata.familyfinaiapp.ui.common.rememberMonthNavigation
import com.rocioplata.familyfinaiapp.ui.dashboard.formatPercent
import com.rocioplata.familyfinaiapp.ui.dashboard.typeLabelRes
import com.rocioplata.familyfinaiapp.ui.main.StaleDataBanner
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.math.BigDecimal
import java.time.YearMonth

/**
 * Pestaña «Reportes» (RF-01 a RF-07): mes, tipo, agrupación, filtros y mes comparado, total y montos de cada grupo con su
 * porcentaje y su comparación, y el gráfico mes a mes. Sin
 * estado: recibe [state] y callbacks. La selección sigue visible al cargar o fallar. Deslizar hacia un lado cambia el
 * mes elegido (no el comparado) y lo que va bajo el selector se anima con cualquier cambio de mes (020); la lista de un
 * monto no tiene selector ni gesto.
 */
@Composable
fun ReportsContent(
    state: ReportsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCurrentMonth: () -> Unit,
    onTypeSelected: (MovementType) -> Unit,
    onGroupingSelected: (ReportGrouping) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onPreviousComparedMonth: () -> Unit = {},
    onNextComparedMonth: () -> Unit = {},
    onTrendRangeSelected: (TrendRange) -> Unit = {},
    filterActions: ReportFilterActions = ReportFilterActions(),
    onOpenAmount: (ReportGroup?) -> Unit = {},
    onCloseAmount: () -> Unit = {},
    onMovementClick: (String) -> Unit = {},
    listState: LazyListState = rememberLazyListState(),
    amountListState: LazyListState = rememberLazyListState(),
) {
    val amountList = state.amountList
    if (amountList != null) {
        AmountMovements(amountList, state, amountListState, onCloseAmount, onMovementClick, modifier)
        return
    }
    val navigation = rememberMonthNavigation(state.canGoNext, onPreviousMonth, onNextMonth)
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().monthSwipe(navigation).testTag("reports_screen"),
        contentPadding = PaddingValues(16.dp),
    ) {
        item(key = "month") {
            MonthSelector(
                month = state.month,
                canGoNext = state.canGoNext,
                isCurrentMonth = state.isCurrentMonth,
                onPreviousMonth = navigation::previous,
                onNextMonth = navigation::next,
                // Reportes no pasa del mes en curso: «Mes actual» siempre avanza.
                onCurrentMonth = { navigation.change(MonthChangeDirection.Next, onCurrentMonth) },
                tagPrefix = "reports",
            )
        }
        monthItem(navigation, key = "type") {
            ChoiceRow(
                title = stringResource(R.string.reports_type_title),
                options = MovementType.entries,
                selected = state.type,
                label = { stringResource(it.typeLabelRes()) },
                tag = { "reports_type_${it.name}" },
                onSelected = onTypeSelected,
            )
        }
        monthItem(navigation, key = "grouping") {
            ChoiceRow(
                title = stringResource(R.string.reports_grouping_title),
                options = ReportGrouping.entries,
                selected = state.grouping,
                label = { stringResource(it.labelRes()) },
                tag = { "reports_grouping_${it.name}" },
                onSelected = onGroupingSelected,
            )
        }
        monthItem(navigation, key = "filters") {
            // Sin catálogos no hay nada que elegir.
            val hasOptions = state.filterOptions.tags.isNotEmpty()
            ActiveFilters(state.filterOptions, enabled = hasOptions, actions = filterActions)
        }
        monthItem(navigation, key = "compare") { ComparedMonth(state, onPreviousComparedMonth, onNextComparedMonth, onRetry) }
        when (val content = state.content) {
            ReportsContentState.Loading -> monthItem(navigation, key = "loading") { LoadingState() }
            ReportsContentState.Error -> monthItem(navigation, key = "error") { ErrorState(onRetry) }
            is ReportsContentState.Content -> {
                if (content.isStale) monthItem(navigation, key = "stale") { StaleDataBanner() }
                if (content.isRefreshing) {
                    monthItem(navigation, key = "refreshing") {
                        LinearProgressIndicator(Modifier.fillMaxWidth().testTag("reports_refreshing"))
                    }
                }
                val comparison = content.report.comparison as? ComparisonStatus.Available
                monthItem(navigation, key = "total") {
                    TotalCard(
                        total = content.report.total,
                        type = state.type,
                        comparison = comparison?.total,
                        comparedMonth = state.comparedMonth,
                        onClick = { onOpenAmount(null) },
                    )
                }
                if (content.report.isMonthEmpty) {
                    monthItem(navigation, key = "empty") {
                        Text(
                            text = stringResource(state.type.reportEmptyRes()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp).testTag("reports_empty"),
                        )
                    }
                }
                if (content.report.isFilterEmpty) {
                    monthItem(navigation, key = "filter-empty") { FilterEmpty(filterActions.onClear) }
                }
                monthItems(navigation, content.report.groups, key = { it.key.tag() }) { group ->
                    GroupRow(group, state.grouping, state.comparedMonth, onClick = { onOpenAmount(group) })
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                monthItem(navigation, key = "trend") { TrendSection(content.trend, state.trendRange, onTrendRangeSelected, onRetry) }
            }
        }
    }
    if (state.isFilterSheetOpen) ReportsFilterSheet(state.filterOptions, filterActions)
}

@Composable
private fun FilterEmpty(onClear: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp).testTag("reports_filter_empty")) {
        Text(
            text = stringResource(R.string.reports_empty_filters),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(onClick = onClear, modifier = Modifier.testTag("reports_filter_empty_clear")) {
            Text(stringResource(R.string.reports_filters_clear))
        }
    }
}

// Opciones excluyentes como fichas: con texto grande pasan a otra línea en vez de cortarse.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> ChoiceRow(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    tag: (T) -> String,
    onSelected: (T) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                FilterChip(
                    selected = option == selected,
                    onClick = { onSelected(option) },
                    label = { Text(label(option)) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag(tag(option)),
                )
            }
        }
    }
}

@Composable
private fun TotalCard(
    total: Money,
    type: MovementType,
    comparison: ReportComparison?,
    comparedMonth: YearMonth,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).testTag("reports_total"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        // La tarjeta pulsable ya agrupa sus textos: se leen juntos con ella.
        Column(Modifier.padding(16.dp)) {
            Text(
                text = stringResource(type.reportTotalRes()),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = total.formatted(),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            if (comparison != null) ComparisonLines(comparison, comparedMonth, "reports_total_comparison")
        }
    }
}

@Composable
private fun GroupRow(group: ReportGroup, grouping: ReportGrouping, comparedMonth: YearMonth, onClick: () -> Unit) {
    val name = group.name ?: group.key.fallbackNameRes(grouping)?.let { stringResource(it) }.orEmpty()
    val details = listOfNotNull(
        group.categoryName,
        stringResource(grouping.archivedRes()).takeIf { group.isArchived },
        formatPercent(group.share),
    ).joinToString(" · ")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClickLabel = stringResource(R.string.reports_amount_open), role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(vertical = 12.dp)
            .testTag("reports_group_${group.key.tag()}"),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(group.amount.formatted(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        group.comparison?.let { ComparisonLines(it, comparedMonth, "reports_group_comparison_${group.key.tag()}") }
    }
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("reports_loading"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.reports_loading),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}

@Composable
private fun ErrorState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("reports_error"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.reports_error),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(onClick = onRetry, modifier = Modifier.padding(top = 8.dp).testTag("reports_retry")) {
            Text(stringResource(R.string.reports_retry))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReportsContentPreview() {
    val group = ReportGroup(
        GroupKey.OfCategory("1"), "Comestibles", null, false, Money(380_000, "CLP"), BigDecimal("100.0"), null,
    )
    FamilyFinAIAppTheme {
        ReportsContent(
            state = ReportsUiState(
                month = YearMonth.of(2026, 12), canGoNext = false, isCurrentMonth = true,
                comparedMonth = YearMonth.of(2026, 11), canGoNextCompared = false,
                type = MovementType.EXPENSE, grouping = ReportGrouping.CATEGORY,
                content = ReportsContentState.Content(
                    Report(Money(380_000, "CLP"), listOf(group), ComparisonStatus.NoData, false, false),
                    isStale = false, isRefreshing = false,
                ),
            ),
            onPreviousMonth = {}, onNextMonth = {}, onCurrentMonth = {}, onTypeSelected = {},
            onGroupingSelected = {}, onRetry = {},
        )
    }
}
