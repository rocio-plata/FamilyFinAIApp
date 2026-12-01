package com.rocioplata.familyfinaiapp.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.auth.AuthValidation

/**
 * «Cambiar contraseña» a pantalla completa (RF-05, RF-06 de la 011): contraseña actual, nueva y su repetición, ocultas y
 * con mostrar/ocultar, y Guardar con progreso. A pantalla completa para que el teclado no tape los campos ni la acción
 * (se desplaza y deja sitio al teclado). Atrás y la X llaman a [onCloseRequest], que con cambios pide confirmar el descarte.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChangePasswordDialog(
    form: ProfileForm.ChangePassword,
    saving: Boolean,
    onPasswordChange: (PasswordField, String) -> Unit,
    onPasswordBlur: (PasswordField) -> Unit,
    onToggleVisibility: (PasswordField) -> Unit,
    onSave: () -> Unit,
    onCloseRequest: () -> Unit,
) {
    val focusRequesters = remember { PasswordField.entries.associateWith { FocusRequester() } }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        focusRequesters.getValue(PasswordField.Current).requestFocus()
    }
    FocusFirstErrorOnInvalidSubmit(form.invalidSubmitCount) {
        PasswordField.entries.firstOrNull { form.field(it).error != null }?.let { focusRequesters.getValue(it).requestFocus() }
    }

    Dialog(
        onDismissRequest = onCloseRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        SystemBarIconsForTheme()
        Scaffold(
            modifier = Modifier.fillMaxSize().testTag("profile_password_dialog"),
            topBar = {
                TopAppBar(
                    title = {
                        Text(stringResource(R.string.profile_password_form_title), modifier = Modifier.semantics { heading() })
                    },
                    navigationIcon = {
                        IconButton(
                            onClick = onCloseRequest,
                            enabled = !saving,
                            modifier = Modifier.testTag("profile_password_close"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.profile_close_form_description))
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
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ProfileFormErrorText(form.error)
                PasswordField.entries.forEach { field ->
                    val last = field == PasswordField.entries.last()
                    ProfileTextField(
                        field = form.field(field),
                        label = stringResource(field.labelRes()),
                        onValueChange = { onPasswordChange(field, it) },
                        onBlur = { onPasswordBlur(field) },
                        enabled = !saving,
                        supporting = if (field == PasswordField.New) {
                            stringResource(R.string.auth_password_helper, AuthValidation.MIN_PASSWORD_LENGTH)
                        } else {
                            null
                        },
                        passwordVisible = field in form.visible,
                        onTogglePasswordVisibility = { onToggleVisibility(field) },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = if (last) ImeAction.Done else ImeAction.Next,
                        ),
                        keyboardActions = if (last) KeyboardActions(onDone = { onSave() }) else KeyboardActions.Default,
                        modifier = Modifier.focusRequester(focusRequesters.getValue(field)).testTag("profile_password_${field.name}"),
                    )
                }
                Spacer(Modifier.size(4.dp))
                // El progreso acompaña al texto, que sigue visible para el lector de pantalla (como en la 003).
                Button(
                    onClick = onSave,
                    enabled = !saving,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("profile_password_save"),
                ) {
                    if (saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = LocalContentColor.current,
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Text(stringResource(R.string.profile_save))
                }
            }
        }
    }
}

/**
 * La ventana del diálogo a pantalla completa no hereda de la actividad el color de los iconos de las barras del sistema:
 * sin esto, en el tema claro la hora y los iconos quedan claros sobre fondo claro y no se ven.
 */
@Composable
private fun SystemBarIconsForTheme() {
    val view = LocalView.current
    val lightBackground = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightBackground
            isAppearanceLightNavigationBars = lightBackground
        }
    }
}
