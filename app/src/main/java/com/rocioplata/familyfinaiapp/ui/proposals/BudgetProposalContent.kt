package com.rocioplata.familyfinaiapp.ui.proposals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.ui.budgets.messageRes
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.YearMonth
import java.util.Currency
import java.util.Locale

data class BudgetProposalActions(
    val onBack: () -> Unit = {},
    val onCheckedChange: (categoryId: String, checked: Boolean) -> Unit = { _, _ -> },
    val onAmountChange: (categoryId: String, text: String) -> Unit = { _, _ -> },
    val onCreate: () -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
    val onDismissDiscard: () -> Unit = {},
    val onNoticeConsumed: () -> Unit = {},
)

/** «Revisar y crear» de una propuesta de presupuestos (RF-10, RF-11 de la 019). Sin estado propio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetProposalContent(state: BudgetProposalUiState, actions: BudgetProposalActions, modifier: Modifier = Modifier) {
    BackHandler(onBack = actions.onBack)
    val snackbar = remember { SnackbarHostState() }
    val noticeText = state.notice?.let { notice ->
        when (notice) {
            BudgetProposalNotice.Offline -> stringResource(BudgetFailure.Offline.messageRes())
            BudgetProposalNotice.MonthNotEditable -> stringResource(R.string.proposal_budgets_month_not_editable)
            is BudgetProposalNotice.Failed -> stringResource(notice.failure.messageRes())
        }
    }
    // Como en `MainScreen`: confirmar el aviso cambia `state.notice` y cancelaría el efecto que lo muestra, así que el
    // texto se guarda aparte y se muestra en otro efecto.
    var pendingMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            pendingMessage = noticeText
            actions.onNoticeConsumed()
        }
    }
    LaunchedEffect(pendingMessage) {
        val message = pendingMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        pendingMessage = null
    }
    Scaffold(
        modifier = modifier.imePadding().testTag("proposal_budgets_screen"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ai_proposals_budgets_title, formatMonth(state.month))) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.testTag("proposal_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.proposal_back_description),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { CreateBar(state, actions.onCreate) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("proposal_budgets_list"),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.proposal_budgets_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            items(state.rows, key = { it.category.id }) { row ->
                BudgetRow(row, state.currency, enabled = !state.isCreating, actions = actions)
                HorizontalDivider()
            }
        }
    }
    if (state.confirmingDiscard) {
        AlertDialog(
            onDismissRequest = actions.onDismissDiscard,
            title = { Text(stringResource(R.string.proposal_discard_title)) },
            text = { Text(stringResource(R.string.proposal_budgets_discard_message)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmDiscard, modifier = Modifier.testTag("proposal_discard_confirm")) {
                    Text(stringResource(R.string.proposal_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onDismissDiscard, modifier = Modifier.testTag("proposal_discard_dismiss")) {
                    Text(stringResource(R.string.proposal_discard_dismiss))
                }
            },
        )
    }
}

@Composable
private fun BudgetRow(row: BudgetProposalRow, currency: String, enabled: Boolean, actions: BudgetProposalActions) {
    val id = row.category.id
    val editable = enabled && row.isEditable
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).testTag("proposal_budget_$id"),
    ) {
        // La casilla y el nombre son un solo control: se marca tocando la fila y se lee como «Comida, casilla».
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = row.checked && !row.alreadyBudgeted,
                    enabled = editable,
                    role = Role.Checkbox,
                    onValueChange = { actions.onCheckedChange(id, it) },
                )
                .testTag("proposal_budget_check_$id"),
        ) {
            Checkbox(checked = row.checked && !row.alreadyBudgeted, onCheckedChange = null, enabled = editable)
            Spacer(Modifier.width(12.dp))
            Text(row.category.name, style = MaterialTheme.typography.titleMedium)
        }
        val error = row.amountError
        OutlinedTextField(
            value = row.amountText,
            onValueChange = { actions.onAmountChange(id, it) },
            label = { Text(stringResource(R.string.proposal_budgets_amount_label, row.category.name)) },
            prefix = { Text(Currency.getInstance(currency).getSymbol(Locale.getDefault())) },
            singleLine = true,
            enabled = editable && row.checked,
            isError = error != null,
            supportingText = if (error != null) {
                { Text(stringResource(error.messageRes())) }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (Money.fractionDigitsOf(currency) > 0) KeyboardType.Decimal else KeyboardType.Number,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth().testTag("proposal_budget_amount_$id"),
        )
        RowStatus(row)
    }
}

@Composable
private fun RowStatus(row: BudgetProposalRow) {
    val text = when (val result = row.result) {
        BudgetRowResult.Created -> stringResource(R.string.proposal_budgets_created)
        BudgetRowResult.Skipped -> stringResource(R.string.proposal_budgets_skipped)
        is BudgetRowResult.Failed -> stringResource(R.string.proposal_budgets_failed, stringResource(result.failure.messageRes()))
        null -> if (row.alreadyBudgeted) stringResource(R.string.proposal_budgets_already) else return
    }
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = if (row.result is BudgetRowResult.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        // El resultado de crear se anuncia (CA-15).
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("proposal_budget_status_${row.category.id}"),
    )
}

@Composable
private fun CreateBar(state: BudgetProposalUiState, onCreate: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        val creating = stringResource(R.string.proposal_budgets_creating)
        Button(
            onClick = onCreate,
            enabled = state.canCreate,
            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 48.dp).testTag("proposal_budgets_create"),
        ) {
            if (state.isCreating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp).semantics { contentDescription = creating },
                    strokeWidth = 2.dp,
                )
            } else {
                val res = if (state.isRetry) R.plurals.proposal_budgets_retry else R.plurals.proposal_budgets_create
                Text(pluralStringResource(res, state.pendingCount, state.pendingCount))
            }
        }
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun BudgetProposalContentPreview() {
    fun category(id: String, name: String) = Category(id, CategoryType.EXPENSE, name, null, CategoryStatus.ACTIVE, emptyList())
    FamilyFinAIAppTheme {
        BudgetProposalContent(
            BudgetProposalUiState(
                month = YearMonth.of(2026, 12),
                currency = "CLP",
                rows = listOf(
                    BudgetProposalRow(category("c-1", "Comida"), "320000", "320000", result = BudgetRowResult.Created),
                    BudgetProposalRow(category("c-2", "Hogar"), "150000", "150000", result = BudgetRowResult.Failed(BudgetFailure.Network)),
                    BudgetProposalRow(category("c-3", "Ocio"), "40000", "40000", checked = false),
                ),
            ),
            BudgetProposalActions(),
        )
    }
}
