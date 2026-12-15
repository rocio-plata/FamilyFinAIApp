package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetOverview
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetRow
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetStatus
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetSummary
import com.rocioplata.familyfinaiapp.domain.budgets.UnbudgetedCategory
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.ui.categories.CategoryColors
import com.rocioplata.familyfinaiapp.ui.categories.CategoryIcons
import com.rocioplata.familyfinaiapp.ui.categories.displayColor
import com.rocioplata.familyfinaiapp.ui.categories.softBackground
import com.rocioplata.familyfinaiapp.ui.common.MonthChangeDirection
import com.rocioplata.familyfinaiapp.ui.common.MonthSelector
import com.rocioplata.familyfinaiapp.ui.common.monthItem
import com.rocioplata.familyfinaiapp.ui.common.monthItems
import com.rocioplata.familyfinaiapp.ui.common.monthSwipe
import com.rocioplata.familyfinaiapp.ui.common.rememberMonthNavigation
import com.rocioplata.familyfinaiapp.ui.main.StaleDataBanner
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import com.rocioplata.familyfinaiapp.ui.theme.Warning
import java.time.YearMonth

/**
 * Pestaña «Presupuestos» (RF-01, RF-06 a RF-08, RF-11, RF-12): selector de mes, resumen, un presupuesto por fila y
 * debajo «Sin presupuesto». Sin estado propio salvo el desplazamiento y la transición de mes. La carga y el error
 * conservan el selector. Deslizar hacia un lado cambia de mes y lo que va bajo el selector se anima con cualquier
 * cambio de mes (020).
 */
@Composable
fun BudgetsContent(
    state: BudgetsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCurrentMonth: () -> Unit,
    modifier: Modifier = Modifier,
    onRetry: () -> Unit = {},
    onCreate: () -> Unit = {},
    onChange: (Budget) -> Unit = {},
    formActions: BudgetFormActions = BudgetFormActions(),
    onNoticeShown: () -> Unit = {},
    onCopyPrevious: () -> Unit = {},
) {
    val snackbar = remember { SnackbarHostState() }
    var message by remember { mutableStateOf<String?>(null) }
    val noticeText = state.notice?.message()
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            message = noticeText
            onNoticeShown()
        }
    }
    // Aparte del efecto anterior: consumir el aviso no debe cancelar el mensaje.
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            message = null
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BudgetsList(state, onPreviousMonth, onNextMonth, onCurrentMonth, onRetry, onCreate, onChange, onCopyPrevious)
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
    state.form?.let { BudgetFormDialog(it, formActions) }
}

@Composable
private fun BudgetsList(
    state: BudgetsUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onCurrentMonth: () -> Unit,
    onRetry: () -> Unit,
    onCreate: () -> Unit,
    onChange: (Budget) -> Unit,
    onCopyPrevious: () -> Unit,
) {
    val navigation = rememberMonthNavigation(state.canGoNext, onPreviousMonth, onNextMonth)
    LazyColumn(
        modifier = Modifier.fillMaxSize().monthSwipe(navigation).testTag("budgets_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "month") {
            MonthSelector(
                month = state.month,
                canGoNext = state.canGoNext,
                isCurrentMonth = state.isCurrentMonth,
                onPreviousMonth = navigation::previous,
                onNextMonth = navigation::next,
                // Desde un mes pasado «Mes actual» avanza; desde uno futuro, retrocede.
                onCurrentMonth = {
                    val direction = if (state.isPast) MonthChangeDirection.Next else MonthChangeDirection.Previous
                    navigation.change(direction, onCurrentMonth)
                },
                tagPrefix = "budgets",
            )
        }
        when (val content = state.content) {
            BudgetsContentState.Loading -> monthItem(navigation, key = "loading") { LoadingState() }
            BudgetsContentState.Error -> monthItem(navigation, key = "error") { ErrorState(onRetry) }
            is BudgetsContentState.Content -> {
                if (content.isStale) {
                    monthItem(navigation, key = "stale") {
                        StaleDataBanner(modifier = Modifier.clip(RoundedCornerShape(12.dp)).testTag("budgets_stale"))
                    }
                }
                if (content.isRefreshing) {
                    monthItem(navigation, key = "refreshing") {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().testTag("budgets_refreshing"))
                    }
                }
                monthItem(navigation, key = "summary") { SummaryCard(content.overview.summary) }
                if (content.overview.rows.isEmpty()) {
                    monthItem(navigation, key = "empty") { EmptyState(state.isPast, content.hasActiveExpenseCategories) }
                } else {
                    monthItems(navigation, content.overview.rows, key = { "budget_${it.budget.id}" }) { row ->
                        BudgetCard(row, onClick = if (content.canEdit) ({ onChange(row.budget) }) else null)
                    }
                }
                if (content.canCopyPrevious) {
                    monthItem(navigation, key = "copy") { CopyPreviousButton(state.isCopying, onCopyPrevious) }
                }
                if (content.canEdit) {
                    if (content.availableCategories.isNotEmpty()) {
                        monthItem(navigation, key = "new") { NewBudgetButton(enabled = !state.isCopying, onClick = onCreate) }
                    } else if (content.hasActiveExpenseCategories) {
                        monthItem(navigation, key = "all_budgeted") { Explanation(R.string.budgets_all_budgeted, "budgets_all_budgeted") }
                    } else if (content.overview.rows.isNotEmpty()) {
                        // Sin presupuestos ya lo dice el mensaje de mes vacío.
                        monthItem(navigation, key = "no_categories") {
                            Explanation(R.string.budgets_empty_no_categories, "budgets_no_categories")
                        }
                    }
                }
                val unbudgeted = content.overview.unbudgeted
                if (unbudgeted.isNotEmpty()) {
                    monthItem(navigation, key = "unbudgeted_title") {
                        Text(
                            text = stringResource(R.string.budgets_unbudgeted_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(top = 8.dp).semantics { heading() }
                                .testTag("budgets_unbudgeted_title"),
                        )
                    }
                    monthItems(navigation, unbudgeted, key = { "unbudgeted_${it.category.id}" }) { UnbudgetedItem(it) }
                }
            }
        }
    }
}

@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp).testTag("budgets_loading"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Text(
            text = stringResource(R.string.budgets_loading),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun ErrorState(onRetry: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp).testTag("budgets_error"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.budgets_error),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.error,
        )
        TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp).testTag("budgets_retry")) {
            Text(stringResource(R.string.budgets_retry))
        }
    }
}

@Composable
private fun EmptyState(isPast: Boolean, hasCategories: Boolean) {
    val text = when {
        isPast -> R.string.budgets_empty_past
        !hasCategories -> R.string.budgets_empty_no_categories
        else -> R.string.budgets_empty
    }
    Explanation(text, "budgets_empty")
}

@Composable
private fun Explanation(text: Int, tag: String) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag(tag),
    )
}

@Composable
private fun NewBudgetButton(enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("budgets_new")) {
        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
        Text(text = stringResource(R.string.budgets_new), modifier = Modifier.padding(start = 8.dp))
    }
}

/** Con la copia en curso se deshabilita y muestra el progreso junto al texto, que sigue visible. */
@Composable
private fun CopyPreviousButton(isCopying: Boolean, onClick: () -> Unit) {
    val copyingDescription = stringResource(R.string.budgets_copying)
    OutlinedButton(
        onClick = onClick,
        enabled = !isCopying,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("budgets_copy_previous"),
    ) {
        if (isCopying) {
            CircularProgressIndicator(
                modifier = Modifier.padding(end = 8.dp).size(18.dp)
                    .semantics { contentDescription = copyingDescription },
                strokeWidth = 2.dp,
            )
        }
        Text(stringResource(R.string.budgets_copy_previous))
    }
}

@Composable
private fun CardSurface(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
        content = content,
    )
}

/** Resumen del mes (RF-07), sin estado: el aviso es solo por categoría. */
@Composable
private fun SummaryCard(summary: BudgetSummary) {
    CardSurface(Modifier.testTag("budgets_summary")) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AmountLine(R.string.budgets_summary_budgeted, summary.budgeted, "budgets_summary_budgeted")
            AmountLine(R.string.budgets_summary_spent, summary.spent, "budgets_summary_spent")
            AmountLine(R.string.budgets_summary_remaining, summary.remaining, "budgets_summary_remaining")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            AmountLine(R.string.budgets_summary_unbudgeted, summary.unbudgeted, "budgets_summary_unbudgeted")
            AmountLine(R.string.budgets_summary_total, summary.total, "budgets_summary_total")
        }
    }
}

/** Etiqueta y monto; con texto grande el monto pasa debajo. El lector de pantalla los dice juntos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountLine(label: Int, amount: Money, tag: String) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().testTag(tag).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = stringResource(label), style = MaterialTheme.typography.bodyMedium)
        Text(text = amount.formatted(), style = MaterialTheme.typography.titleSmall)
    }
}

/**
 * Un presupuesto (RF-01, RF-06). Se anuncia entero, como una sola unidad. [onClick] es nulo en los meses de solo
 * consulta (RF-11).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetCard(row: BudgetRow, onClick: (() -> Unit)?) {
    val status = stringResource(row.status.labelRes())
    val description = stringResource(
        if (row.isArchived) R.string.budgets_row_archived_description else R.string.budgets_row_description,
        row.category.name,
        row.budget.limit.formatted(),
        row.spent.formatted(),
        row.remaining.formatted(),
        status,
    )
    val statusColor = row.status.color()
    val actionLabel = stringResource(R.string.budgets_change_action)
    val clickable = if (onClick == null) Modifier else Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
    CardSurface(
        Modifier.testTag("budget_${row.category.id}")
            // La semántica se sustituye entera: la acción se declara también aquí.
            .clearAndSetSemantics {
                contentDescription = description
                if (onClick != null) {
                    role = Role.Button
                    onClick(label = actionLabel) {
                        onClick()
                        true
                    }
                }
            }
            .then(clickable),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CategoryHeading(row.category, row.colorPosition, row.isArchived)
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = stringResource(R.string.budgets_row_spent_of, row.spent.formatted(), row.budget.limit.formatted()),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.budgets_row_remaining, row.remaining.formatted()),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            val progress = row.progress.toFloat()
            LinearProgressIndicator(
                progress = { progress },
                color = statusColor,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                drawStopIndicator = {},
                modifier = Modifier.fillMaxWidth().heightIn(min = 8.dp),
            )
            // El texto va en el color de siempre: el ámbar no llega al contraste de un texto pequeño.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(row.status.icon(), contentDescription = null, tint = statusColor, modifier = Modifier.size(20.dp))
                Text(text = status, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun CategoryHeading(category: Category, colorPosition: Int, isArchived: Boolean) {
    val tone = CategoryColors.resolve(category.color, colorPosition).displayColor()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(shape = RoundedCornerShape(12.dp), color = tone.softBackground(), modifier = Modifier.size(40.dp)) {
            Icon(
                imageVector = CategoryIcons.displayOf(category.icon).icon,
                contentDescription = null,
                tint = tone,
                modifier = Modifier.padding(8.dp),
            )
        }
        Column {
            Text(text = category.name, style = MaterialTheme.typography.titleMedium)
            if (isArchived) {
                Text(
                    text = stringResource(R.string.budgets_archived),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Gasto de una categoría sin presupuesto (RF-12): sin límite, barra ni estado. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnbudgetedItem(entry: UnbudgetedCategory) {
    val description = stringResource(
        if (entry.isArchived) R.string.budgets_unbudgeted_archived_description else R.string.budgets_unbudgeted_description,
        entry.category.name,
        entry.spent.formatted(),
    )
    CardSurface(
        Modifier.testTag("budgets_unbudgeted_${entry.category.id}")
            .clearAndSetSemantics { contentDescription = description },
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryHeading(entry.category, entry.colorPosition, entry.isArchived)
            Text(text = entry.spent.formatted(), style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun BudgetStatus.color(): Color = when (this) {
    BudgetStatus.WITHIN -> MaterialTheme.colorScheme.primary
    BudgetStatus.NEAR -> Warning
    BudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.error
}

private fun BudgetStatus.icon(): ImageVector = when (this) {
    BudgetStatus.WITHIN -> Icons.Filled.CheckCircle
    BudgetStatus.NEAR -> Icons.Filled.Warning
    BudgetStatus.EXCEEDED -> Icons.Filled.Error
}

private fun previewState(): BudgetsUiState {
    val month = YearMonth.of(2026, 12)
    fun category(id: String, name: String, status: CategoryStatus = CategoryStatus.ACTIVE) =
        Category(id, CategoryType.EXPENSE, name, null, status, emptyList())
    fun row(position: Int, name: String, spent: Long, status: BudgetStatus) = BudgetRow(
        Budget("b-$position", "c-$position", month, Money(200_000, "CLP")),
        category("c-$position", name),
        Money(spent, "CLP"),
        position,
        status,
    )
    return BudgetsUiState(
        month = month,
        canGoNext = true,
        isCurrentMonth = true,
        isPast = false,
        content = BudgetsContentState.Content(
            overview = BudgetOverview(
                rows = listOf(
                    row(0, "Alimentación", 90_000, BudgetStatus.WITHIN),
                    row(1, "Transporte", 170_000, BudgetStatus.NEAR),
                    row(2, "Salud", 230_000, BudgetStatus.EXCEEDED),
                ),
                unbudgeted = listOf(
                    UnbudgetedCategory(category("c-9", "Regalos", CategoryStatus.DEPRECATED), Money(15_000, "CLP"), 3),
                ),
                summary = BudgetSummary(Money(600_000, "CLP"), Money(490_000, "CLP"), Money(15_000, "CLP")),
            ),
            isStale = false,
            isRefreshing = false,
            hasActiveExpenseCategories = true,
            canEdit = true,
            canCopyPrevious = false,
        ),
    )
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun BudgetsContentPreview() {
    FamilyFinAIAppTheme { BudgetsContent(previewState(), {}, {}, {}) }
}

@Preview(showBackground = true, name = "Mes pasado sin presupuestos")
@Composable
private fun BudgetsEmptyPreview() {
    val zero = Money.zero("CLP")
    val state = previewState().copy(isCurrentMonth = false, isPast = true)
    val content = (state.content as BudgetsContentState.Content).copy(
        overview = BudgetOverview(emptyList(), emptyList(), BudgetSummary(zero, zero, zero)),
        canEdit = false,
    )
    FamilyFinAIAppTheme { BudgetsContent(state.copy(content = content), {}, {}, {}) }
}
