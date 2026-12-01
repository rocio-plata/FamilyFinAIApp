package com.rocioplata.familyfinaiapp.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import com.rocioplata.familyfinaiapp.domain.auth.AuthValidation

/**
 * «Editar nombre» (RF-04 de la 011): el nombre con contador «n / 60», el error junto al campo y Guardar con progreso.
 * Atrás, tocar fuera y Cancelar llaman a [onCloseRequest], que con cambios pide confirmar el descarte.
 */
@Composable
fun EditNameDialog(
    form: ProfileForm.EditName,
    saving: Boolean,
    onNameChange: (String) -> Unit,
    onNameBlur: () -> Unit,
    onSave: () -> Unit,
    onCloseRequest: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    // Se espera a un fotograma: en la primera composición de la ventana del diálogo el campo aún no está listo.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusRequester.requestFocus()
    }
    FocusFirstErrorOnInvalidSubmit(form.invalidSubmitCount) { focusRequester.requestFocus() }
    val savingDescription = stringResource(R.string.profile_saving)

    AlertDialog(
        onDismissRequest = onCloseRequest,
        title = { Text(stringResource(R.string.profile_name_form_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ProfileFormErrorText(form.error)
                ProfileTextField(
                    field = form.name,
                    label = stringResource(R.string.profile_field_name),
                    onValueChange = onNameChange,
                    onBlur = onNameBlur,
                    enabled = !saving,
                    supporting = stringResource(
                        R.string.profile_name_counter,
                        form.name.value.length,
                        AuthValidation.MAX_DISPLAY_NAME_LENGTH,
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSave() }),
                    modifier = Modifier.focusRequester(focusRequester).testTag("profile_name_field"),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onSave, enabled = !saving, modifier = Modifier.testTag("profile_name_save")) {
                if (saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp).semantics { contentDescription = savingDescription },
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(stringResource(R.string.profile_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onCloseRequest, enabled = !saving, modifier = Modifier.testTag("profile_name_cancel")) {
                Text(stringResource(R.string.profile_cancel))
            }
        },
        modifier = Modifier.testTag("profile_name_dialog"),
    )
}
