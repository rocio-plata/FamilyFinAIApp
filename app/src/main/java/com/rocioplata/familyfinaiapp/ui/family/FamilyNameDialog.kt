package com.rocioplata.familyfinaiapp.ui.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.family.FamilyNameRules

/**
 * Cambiar el nombre de la familia (RF-01 de la 022), con el contador y el error junto al campo. Atrás, Cancelar y tocar
 * fuera piden confirmar el descarte si hay cambios.
 */
@Composable
fun FamilyNameDialog(form: FamilyNameFormState, actions: NameActions) {
    val focusRequester = remember { FocusRequester() }
    // Se espera a un fotograma: en la primera composición de la ventana del diálogo el campo aún no está listo.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusRequester.requestFocus()
    }
    val savingDescription = stringResource(R.string.family_name_saving)
    AlertDialog(
        onDismissRequest = actions.onClose,
        title = { Text(stringResource(R.string.family_name_dialog_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = form.text,
                    onValueChange = actions.onChange,
                    label = { Text(stringResource(R.string.family_create_name_label)) },
                    singleLine = true,
                    enabled = !form.isSaving,
                    isError = form.error != null,
                    supportingText = {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = form.error?.let { stringResource(it.messageRes()) }.orEmpty(),
                                modifier = Modifier.weight(1f).testTag("family_name_error"),
                            )
                            Text(
                                text = stringResource(R.string.family_create_counter, form.text.length, FamilyNameRules.MAX_NAME_LENGTH),
                                modifier = Modifier.testTag("family_name_counter"),
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { actions.onSubmit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).testTag("family_name_field"),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = actions.onSubmit,
                enabled = !form.isSaving,
                modifier = Modifier.heightIn(min = 48.dp).testTag("family_name_save"),
            ) {
                if (form.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp).semantics { contentDescription = savingDescription },
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(R.string.family_name_save))
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = actions.onClose,
                enabled = !form.isSaving,
                modifier = Modifier.heightIn(min = 48.dp).testTag("family_name_cancel"),
            ) { Text(stringResource(R.string.family_manage_dialog_cancel)) }
        },
    )
    if (form.confirmingDiscard) {
        AlertDialog(
            onDismissRequest = actions.onDismissDiscard,
            title = { Text(stringResource(R.string.family_name_discard_title)) },
            text = { Text(stringResource(R.string.family_create_discard_message)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmDiscard, modifier = Modifier.testTag("family_name_discard_confirm")) {
                    Text(stringResource(R.string.family_name_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onDismissDiscard, modifier = Modifier.testTag("family_name_discard_keep")) {
                    Text(stringResource(R.string.family_create_discard_keep))
                }
            },
        )
    }
}
