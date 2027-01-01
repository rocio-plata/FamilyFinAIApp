package com.rocioplata.familyfinaiapp.ui.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.family.DeletionImpact
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.ui.common.SystemBarIconsForTheme
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme

/**
 * Eliminar la familia en dos pasos (RF-04, RF-05 de la 022): qué se pierde y, después, escribir su nombre. A pantalla
 * completa para que quepa con fuente grande y con el teclado abierto. Atrás y la X cierran sin eliminar nada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeleteFamilyDialog(
    familyName: String,
    deletion: FamilyDeletion,
    canConfirm: Boolean,
    actions: DeletionActions,
) {
    val locked = deletion == FamilyDeletion.LoadingImpact || (deletion as? FamilyDeletion.Confirm)?.isDeleting == true
    Dialog(
        onDismissRequest = actions.onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        SystemBarIconsForTheme()
        Scaffold(
            modifier = Modifier.fillMaxSize().testTag("family_delete_dialog"),
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.family_delete_title), modifier = Modifier.semantics { heading() }) },
                    navigationIcon = {
                        IconButton(onClick = actions.onClose, enabled = !locked, modifier = Modifier.testTag("family_delete_close")) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.family_delete_close_description))
                        }
                    },
                )
            },
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .padding(innerPadding)
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                when (deletion) {
                    FamilyDeletion.LoadingImpact -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.testTag("family_delete_loading"),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                        Text(stringResource(R.string.family_delete_loading), style = MaterialTheme.typography.bodyLarge)
                    }
                    is FamilyDeletion.ImpactError -> ImpactErrorStep(deletion.failure, actions)
                    is FamilyDeletion.Risks -> RisksStep(familyName, deletion, actions)
                    is FamilyDeletion.Confirm -> ConfirmStep(familyName, deletion, canConfirm, actions)
                }
            }
        }
    }
}

@Composable
private fun ImpactErrorStep(failure: FamilyAccessFailure, actions: DeletionActions) {
    ErrorText(
        text = stringResource(
            if (failure == FamilyAccessFailure.Offline) R.string.family_delete_impact_offline else R.string.family_delete_impact_error,
        ),
        tag = "family_delete_impact_error",
    )
    Button(
        onClick = actions.onRetryImpact,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("family_delete_retry"),
    ) { Text(stringResource(R.string.family_manage_members_retry)) }
    CancelButton(actions)
}

@Composable
private fun RisksStep(familyName: String, step: FamilyDeletion.Risks, actions: DeletionActions) {
    val impact = step.impact
    if (step.nameChanged) ErrorText(stringResource(R.string.family_delete_name_changed, familyName), "family_delete_name_changed")
    Text(
        text = stringResource(R.string.family_delete_risks_title, familyName),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() }.testTag("family_delete_risks_title"),
    )
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Filled.Warning, contentDescription = null)
            Text(stringResource(R.string.family_delete_irreversible), style = MaterialTheme.typography.titleMedium)
        }
    }
    val lost = lostItems(impact)
    RisksGroup(R.string.family_delete_lost_title) {
        if (lost.isEmpty()) Text(stringResource(R.string.family_delete_lost_empty)) else lost.forEach { Text("• $it") }
    }
    val others = impact.members - 1
    if (others > 0) {
        RisksGroup(R.string.family_delete_members_title) {
            Text(pluralStringResource(R.plurals.family_delete_members, others, others), Modifier.testTag("family_delete_members"))
        }
    }
    if (impact.transfers > 0) {
        RisksGroup(R.string.family_delete_transfers_title) {
            Text(
                pluralStringResource(R.plurals.family_delete_transfers, impact.transfers, impact.transfers),
                Modifier.testTag("family_delete_transfers"),
            )
        }
    }
    OutlinedButton(
        onClick = actions.onContinue,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("family_delete_continue"),
    ) { Text(stringResource(R.string.family_delete_continue)) }
    CancelButton(actions)
}

/** Solo lo que la familia tiene: una cantidad en cero no se muestra. */
@Composable
private fun lostItems(impact: DeletionImpact): List<String> = listOf(
    R.plurals.family_delete_movements to impact.movements,
    R.plurals.family_delete_budgets to impact.budgets,
    R.plurals.family_delete_categories to impact.categories,
    R.plurals.family_delete_payment_methods to impact.paymentMethods,
).filter { (_, count) -> count > 0 }.map { (text, count) -> pluralStringResource(text, count, count) }

@Composable
private fun RisksGroup(titleRes: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

@Composable
private fun ConfirmStep(familyName: String, step: FamilyDeletion.Confirm, canConfirm: Boolean, actions: DeletionActions) {
    val error = when (val error = step.error) {
        null -> null
        DeletionError.NotDeleted -> stringResource(R.string.family_delete_error_not_deleted)
        DeletionError.Unknown -> stringResource(R.string.family_delete_error_unknown)
        is DeletionError.Failure -> stringResource(error.failure.messageRes())
    }
    if (error != null) ErrorText(error, "family_delete_error")
    Text(stringResource(R.string.family_delete_confirm_message), style = MaterialTheme.typography.bodyLarge)
    Text(familyName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.testTag("family_delete_confirm_name"))
    OutlinedTextField(
        value = step.text,
        onValueChange = actions.onTextChange,
        label = { Text(stringResource(R.string.family_create_name_label)) },
        supportingText = { Text(stringResource(R.string.family_delete_confirm_hint)) },
        singleLine = true,
        enabled = !step.isDeleting,
        // Sin autocorrección: el nombre se escribe tal cual.
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.None,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        // «Listo» solo cierra el teclado: eliminar exige tocar el botón.
        keyboardActions = KeyboardActions.Default,
        modifier = Modifier.fillMaxWidth().testTag("family_delete_field"),
    )
    val disabledReason = stringResource(R.string.family_delete_confirm_disabled)
    Button(
        onClick = actions.onConfirm,
        enabled = canConfirm && !step.isDeleting,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.error,
            contentColor = MaterialTheme.colorScheme.onError,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .semantics { if (!canConfirm) stateDescription = disabledReason }
            .testTag("family_delete_confirm"),
    ) {
        // El progreso acompaña al texto, que sigue visible para el lector de pantalla.
        if (step.isDeleting) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
            Spacer(Modifier.width(12.dp))
        }
        Text(stringResource(if (step.isDeleting) R.string.family_delete_deleting else R.string.family_delete_confirm))
    }
    CancelButton(actions, enabled = !step.isDeleting)
}

@Composable
private fun CancelButton(actions: DeletionActions, enabled: Boolean = true) {
    Button(
        onClick = actions.onClose,
        enabled = enabled,
        colors = ButtonDefaults.filledTonalButtonColors(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("family_delete_cancel"),
    ) { Text(stringResource(R.string.family_manage_dialog_cancel)) }
}

@Composable
private fun ErrorText(text: String, tag: String) {
    Text(
        text = text,
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag(tag),
    )
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun DeleteFamilyDialogPreview() {
    FamilyFinAIAppTheme {
        DeleteFamilyDialog(
            familyName = "Familia Plata",
            deletion = FamilyDeletion.Risks(DeletionImpact(128, 6, 14, 4, 3, 2)),
            canConfirm = false,
            actions = DeletionActions(),
        )
    }
}
