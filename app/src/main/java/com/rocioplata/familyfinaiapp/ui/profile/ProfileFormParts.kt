package com.rocioplata.familyfinaiapp.ui.profile

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import com.rocioplata.familyfinaiapp.R

/**
 * Campo de los formularios de «Perfil», como el de la 003: etiqueta visible, error como texto anunciado y, si
 * [onTogglePasswordVisibility] no es nulo, contraseña oculta por defecto con un control para mostrarla. [onBlur] se llama
 * al perder el foco después de haberlo tenido. El cursor empieza al final del texto (al editar el nombre se escribe
 * detrás del actual) y vuelve al final si el ViewModel cambia el texto, por ejemplo al aplicar el tope.
 */
@Composable
internal fun ProfileTextField(
    field: ProfileFieldState,
    label: String,
    onValueChange: (String) -> Unit,
    onBlur: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    passwordVisible: Boolean = false,
    onTogglePasswordVisibility: (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var hadFocus by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf(TextFieldValue(field.value, TextRange(field.value.length))) }
    val shown = if (edited.text == field.value) edited else TextFieldValue(field.value, TextRange(field.value.length))
    val errorText = field.error?.message()
    OutlinedTextField(
        value = shown,
        onValueChange = {
            edited = it
            if (it.text != field.value) onValueChange(it.text)
        },
        label = { Text(label) },
        trailingIcon = onTogglePasswordVisibility?.let { toggle ->
            {
                IconButton(onClick = toggle, enabled = enabled) {
                    Icon(
                        imageVector = if (passwordVisible) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = stringResource(
                            if (passwordVisible) R.string.auth_password_hide else R.string.auth_password_show,
                        ),
                    )
                }
            }
        },
        visualTransformation = if (onTogglePasswordVisibility == null || passwordVisible) {
            VisualTransformation.None
        } else {
            PasswordVisualTransformation()
        },
        isError = errorText != null,
        supportingText = (errorText ?: supporting)?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        modifier = modifier
            .fillMaxWidth()
            .semantics { if (errorText != null) error(errorText) }
            .onFocusChanged { focus ->
                if (focus.isFocused) {
                    hadFocus = true
                } else if (hadFocus) {
                    hadFocus = false
                    onBlur()
                }
            },
    )
}

/** Error del formulario que no es de un campo (sin conexión, genérico): se anuncia al aparecer. */
@Composable
internal fun ProfileFormErrorText(error: ProfileFormError?) {
    if (error == null) return
    Text(
        text = stringResource(error.messageRes()),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("profile_form_error"),
    )
}

/**
 * Cuando un guardado es rechazado por la validación, [focusFirstError] lleva el foco al primer campo con error. Se
 * recuerda cuántos rechazos ya se atendieron para no volver a mover el foco al recrear la pantalla (como en la 003).
 */
@Composable
internal fun FocusFirstErrorOnInvalidSubmit(invalidSubmitCount: Int, focusFirstError: () -> Unit) {
    var handled by rememberSaveable { mutableIntStateOf(invalidSubmitCount) }
    LaunchedEffect(invalidSubmitCount) {
        if (invalidSubmitCount == handled) return@LaunchedEffect
        handled = invalidSubmitCount
        focusFirstError()
    }
}

@Composable
internal fun DiscardChangesDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.profile_discard_title)) },
        text = { Text(stringResource(R.string.profile_discard_message), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("profile_discard_confirm")) {
                Text(stringResource(R.string.profile_discard_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("profile_discard_keep")) {
                Text(stringResource(R.string.profile_discard_keep_editing))
            }
        },
    )
}
