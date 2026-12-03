package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.money.Money
import java.util.Currency
import java.util.Locale

/** Lo que se puede pedir desde el diálogo y sus confirmaciones. */
data class BudgetFormActions(
    val onCategorySelected: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onCloseRequest: () -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
    val onDismissDiscard: () -> Unit = {},
    val onRequestRemoval: () -> Unit = {},
    val onConfirmRemoval: () -> Unit = {},
    val onDismissRemoval: () -> Unit = {},
)

/**
 * Crear un presupuesto o cambiarlo (RF-02, RF-03, RF-05): categoría (solo se elige al crear), monto y, al cambiar,
 * «Quitar». El contenido se desplaza y deja sitio al teclado. Atrás, tocar fuera y «Cancelar» pasan por
 * [BudgetFormActions.onCloseRequest].
 */
@Composable
fun BudgetFormDialog(state: BudgetFormUiState, actions: BudgetFormActions) {
    val form = state.form
    val isCreate = form.target == BudgetFormTarget.Create

    AlertDialog(
        onDismissRequest = actions.onCloseRequest,
        modifier = Modifier.imePadding().testTag("budget_form"),
        title = {
            Text(stringResource(if (isCreate) R.string.budgets_form_title_create else R.string.budgets_form_title_change))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                form.failure?.let {
                    Text(
                        text = stringResource(it.messageRes()),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("budget_form_failure"),
                    )
                }
                if (isCreate) {
                    CategoryField(state, actions.onCategorySelected)
                } else {
                    Text(
                        text = state.selected?.category?.name.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("budget_form_category_name"),
                    )
                }
                AmountField(form, actions)
                if (!isCreate) RemoveButton(form, actions.onRequestRemoval)
            }
        },
        confirmButton = {
            ProgressButton(
                text = stringResource(R.string.budgets_form_save),
                progressDescription = stringResource(R.string.budgets_form_saving),
                inProgress = form.isSaving,
                enabled = !form.isBusy,
                onClick = actions.onSave,
                modifier = Modifier.testTag("budget_form_save"),
            )
        },
        dismissButton = {
            TextButton(
                onClick = actions.onCloseRequest,
                enabled = !form.isBusy,
                modifier = Modifier.testTag("budget_form_cancel"),
            ) { Text(stringResource(R.string.budgets_form_cancel)) }
        },
    )

    if (form.confirmingDiscard) {
        ConfirmationDialog(
            title = R.string.budgets_discard_title,
            message = R.string.budgets_discard_message,
            confirm = R.string.budgets_discard_confirm,
            dismiss = R.string.budgets_discard_keep_editing,
            tag = "budget_discard",
            onConfirm = actions.onConfirmDiscard,
            onDismiss = actions.onDismissDiscard,
        )
    }
    if (form.confirmingRemoval) {
        ConfirmationDialog(
            title = R.string.budgets_remove_title,
            message = R.string.budgets_remove_message,
            confirm = R.string.budgets_remove_confirm,
            dismiss = R.string.budgets_form_cancel,
            tag = "budget_remove",
            onConfirm = actions.onConfirmRemoval,
            onDismiss = actions.onDismissRemoval,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryField(state: BudgetFormUiState, onSelected: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val form = state.form
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (!form.isBusy) expanded = it }) {
        OutlinedTextField(
            value = state.selected?.category?.name.orEmpty(),
            onValueChange = {},
            readOnly = true,
            enabled = !form.isBusy,
            label = { Text(stringResource(R.string.budgets_form_category_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            isError = form.categoryMissing,
            supportingText = if (form.categoryMissing) {
                { Text(stringResource(R.string.budgets_form_error_category)) }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .testTag("budget_form_category"),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            state.options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.category.name) },
                    onClick = {
                        expanded = false
                        onSelected(option.category.id)
                    },
                    modifier = Modifier.testTag("budget_form_option_${option.category.id}"),
                )
            }
        }
    }
}

@Composable
private fun AmountField(form: BudgetFormState, actions: BudgetFormActions) {
    val decimals = Money.fractionDigitsOf(form.currency)
    val error = form.amountError
    OutlinedTextField(
        value = form.amountText,
        onValueChange = actions.onAmountChange,
        label = { Text(stringResource(R.string.budgets_form_amount_label)) },
        prefix = { Text(Currency.getInstance(form.currency).getSymbol(Locale.getDefault())) },
        singleLine = true,
        enabled = !form.isBusy,
        isError = error != null,
        supportingText = if (error != null) {
            { Text(stringResource(error.messageRes())) }
        } else {
            null
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = if (decimals > 0) KeyboardType.Decimal else KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { actions.onSave() }),
        modifier = Modifier.fillMaxWidth().testTag("budget_form_amount"),
    )
}

@Composable
private fun RemoveButton(form: BudgetFormState, onClick: () -> Unit) {
    ProgressButton(
        text = stringResource(R.string.budgets_form_remove),
        progressDescription = stringResource(R.string.budgets_form_removing),
        inProgress = form.isRemoving,
        enabled = !form.isBusy,
        onClick = onClick,
        destructive = true,
        modifier = Modifier.testTag("budget_form_remove"),
    )
}

@Composable
private fun ProgressButton(
    text: String,
    progressDescription: String,
    inProgress: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    TextButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp)) {
        if (inProgress) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp).semantics { contentDescription = progressDescription },
                strokeWidth = 2.dp,
            )
        } else if (destructive && enabled) {
            Text(text, color = MaterialTheme.colorScheme.error)
        } else {
            Text(text)
        }
    }
}

@Composable
private fun ConfirmationDialog(
    title: Int,
    message: Int,
    confirm: Int,
    dismiss: Int,
    tag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("${tag}_confirm")) { Text(stringResource(confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("${tag}_keep")) { Text(stringResource(dismiss)) }
        },
    )
}
