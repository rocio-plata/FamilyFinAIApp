package com.rocioplata.familyfinaiapp.ui.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.assistant.Highlight
import com.rocioplata.familyfinaiapp.domain.dashboard.MonthComparison
import com.rocioplata.familyfinaiapp.ui.dashboard.VariationChip
import com.rocioplata.familyfinaiapp.ui.movements.formatDay
import com.rocioplata.familyfinaiapp.ui.movements.formatted

/**
 * «Lo destacado del mes» dentro de la lista de la pestaña «IA» (RF-01 a RF-04 de la 018). Las variaciones usan el
 * mismo indicador que el dashboard (flecha, signo y descripción además del color). Solo el mayor gasto se puede tocar.
 */
internal fun LazyListScope.highlightsSection(state: HighlightsUiState, onOpenMovement: (movementId: String) -> Unit) {
    item(key = "highlights_title") {
        Text(
            text = stringResource(R.string.ai_highlights_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
        )
    }
    when (state) {
        HighlightsUiState.Loading -> item(key = "highlights_loading") {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag("ai_highlights_loading"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(stringResource(R.string.ai_highlights_loading), style = MaterialTheme.typography.bodyMedium)
            }
        }
        HighlightsUiState.Unavailable -> item(key = "highlights_unavailable") {
            Message(R.string.ai_highlights_unavailable, "ai_highlights_unavailable")
        }
        is HighlightsUiState.Empty -> {
            if (state.isStale) item(key = "highlights_stale") { Stale() }
            item(key = "highlights_empty") { Message(R.string.ai_highlights_empty, "ai_highlights_empty") }
        }
        is HighlightsUiState.Content -> {
            if (state.isStale) item(key = "highlights_stale") { Stale() }
            itemsIndexed(state.items, key = { index, _ -> "highlight_$index" }) { index, highlight ->
                HighlightRow(highlight, index, onOpenMovement)
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
        }
    }
}

@Composable
private fun HighlightRow(highlight: Highlight, index: Int, onOpenMovement: (String) -> Unit) {
    val base = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    val modifier = if (highlight is Highlight.LargestExpense) {
        val label = stringResource(R.string.ai_highlights_largest_open)
        base.clickable(onClickLabel = label) { onOpenMovement(highlight.movement.id) }
    } else {
        base.semantics(mergeDescendants = true) {}
    }
    Column(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 10.dp).testTag("ai_highlight_$index"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (highlight) {
            is Highlight.BudgetExceeded -> {
                Title(stringResource(R.string.ai_highlights_budget_exceeded_title, highlight.category.name))
                Detail(
                    stringResource(
                        R.string.ai_highlights_budget_exceeded_detail,
                        highlight.exceededBy.formatted(),
                        highlight.spent.formatted(),
                        highlight.limit.formatted(),
                    ),
                )
            }
            is Highlight.BudgetNear -> {
                Title(stringResource(R.string.ai_highlights_budget_near_title, highlight.category.name))
                Detail(stringResource(R.string.ai_highlights_budget_near_detail, highlight.remaining.formatted(), highlight.limit.formatted()))
            }
            is Highlight.BudgetProjected -> {
                Title(stringResource(R.string.ai_highlights_budget_projected_title, highlight.category.name, highlight.reachDay))
                Detail(
                    stringResource(
                        R.string.ai_highlights_budget_projected_detail,
                        highlight.projected.formatted(),
                        highlight.limit.formatted(),
                        highlight.spent.formatted(),
                    ),
                )
            }
            is Highlight.MonthTotals -> {
                Title(stringResource(R.string.ai_highlights_month_expenses, highlight.expenses.formatted()))
                highlight.expenseComparison?.let { VariationChip(it) }
                Title(stringResource(R.string.ai_highlights_month_income, highlight.income.formatted()))
                highlight.incomeComparison?.let { VariationChip(it) }
            }
            is Highlight.CategoryVariation -> {
                Title(stringResource(R.string.ai_highlights_category_title, highlight.category.name, highlight.current.formatted()))
                VariationChip(
                    MonthComparison(
                        current = highlight.current,
                        previous = highlight.previous,
                        variationPercent = highlight.variation.percent,
                        direction = highlight.variation.direction,
                        outcome = highlight.variation.outcome,
                    ),
                )
                Detail(stringResource(R.string.ai_highlights_category_detail, highlight.previous.formatted()))
            }
            is Highlight.LargestExpense -> {
                Title(stringResource(R.string.ai_highlights_largest_title, highlight.movement.title))
                Detail(
                    stringResource(
                        R.string.ai_highlights_largest_detail,
                        highlight.movement.amount.formatted(),
                        highlight.category?.name ?: stringResource(R.string.ai_highlights_largest_no_category),
                        formatDay(highlight.movement.date),
                    ),
                )
            }
        }
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge)

@Composable
private fun Detail(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Message(res: Int, tag: String) = Text(
    text = stringResource(res),
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag(tag),
)

@Composable
private fun Stale() = Message(R.string.header_stale_data_banner, "ai_highlights_stale")
