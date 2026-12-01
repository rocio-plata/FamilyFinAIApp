package com.rocioplata.familyfinaiapp.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.header.avatarInitial
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme

/** Acciones de «Perfil» que decide el ViewModel. */
data class ProfileActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onEditName: () -> Unit = {},
    val onChangePassword: () -> Unit = {},
    val onLogout: () -> Unit = {},
    val onConfirmLogout: () -> Unit = {},
    val onDismissLogout: () -> Unit = {},
    val onMessageConsumed: () -> Unit = {},
    val onNameChange: (String) -> Unit = {},
    val onNameBlur: () -> Unit = {},
    val onSaveName: () -> Unit = {},
    val onPasswordChange: (PasswordField, String) -> Unit = { _, _ -> },
    val onPasswordBlur: (PasswordField) -> Unit = {},
    val onTogglePasswordVisibility: (PasswordField) -> Unit = {},
    val onSavePassword: () -> Unit = {},
    val onCloseForm: () -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
    val onDismissDiscard: () -> Unit = {},
)

/**
 * «Perfil» a pantalla completa (RF-02 a RF-07 de la 011): avatar, nombre visible y correo (no editable), y las
 * acciones «Editar nombre», «Cambiar contraseña» y «Cerrar sesión», con sus formularios y confirmaciones encima. Sin
 * estado. Atrás lo decide el ViewModel, que cierra primero lo que esté abierto encima.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileContent(
    state: ProfileUiState,
    modifier: Modifier = Modifier,
    actions: ProfileActions = ProfileActions(),
) {
    BackHandler(onBack = actions.onBack)
    val snackbar = remember { SnackbarHostState() }
    val message = state.message
    val messageText = message?.let { stringResource(it.messageRes()) }
    LaunchedEffect(message) {
        if (messageText != null) {
            snackbar.showSnackbar(messageText)
            actions.onMessageConsumed()
        }
    }

    Scaffold(
        modifier = modifier.testTag("profile_screen"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.profile_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.testTag("profile_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.profile_back_description),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ProfileAvatar(state.displayName)
            Spacer(Modifier.size(16.dp))
            state.displayName?.let { name ->
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp).testTag("profile_name"),
                )
            }
            Spacer(Modifier.size(8.dp))
            EmailSection(state.email, onRetry = actions.onRetry)
            Spacer(Modifier.size(24.dp))
            HorizontalDivider()
            val enabled = !state.isBusy
            ProfileActionRow(
                icon = Icons.Outlined.Edit,
                label = stringResource(R.string.profile_action_edit_name),
                enabled = enabled,
                onClick = actions.onEditName,
                tag = "profile_edit_name",
            )
            ProfileActionRow(
                icon = Icons.Outlined.Lock,
                label = stringResource(R.string.profile_action_change_password),
                enabled = enabled,
                onClick = actions.onChangePassword,
                tag = "profile_change_password",
            )
            HorizontalDivider()
            ProfileActionRow(
                icon = Icons.AutoMirrored.Outlined.Logout,
                label = stringResource(R.string.profile_action_logout),
                enabled = enabled,
                onClick = actions.onLogout,
                tag = "profile_logout",
                color = MaterialTheme.colorScheme.error,
                inProgress = state.operation == ProfileOperation.LoggingOut,
            )
        }
    }

    when (val form = state.form) {
        is ProfileForm.EditName -> EditNameDialog(
            form = form,
            saving = state.operation == ProfileOperation.SavingName,
            onNameChange = actions.onNameChange,
            onNameBlur = actions.onNameBlur,
            onSave = actions.onSaveName,
            onCloseRequest = actions.onCloseForm,
        )
        is ProfileForm.ChangePassword -> ChangePasswordDialog(
            form = form,
            saving = state.operation == ProfileOperation.SavingPassword,
            onPasswordChange = actions.onPasswordChange,
            onPasswordBlur = actions.onPasswordBlur,
            onToggleVisibility = actions.onTogglePasswordVisibility,
            onSave = actions.onSavePassword,
            onCloseRequest = actions.onCloseForm,
        )
        null -> Unit
    }
    if (state.form != null && state.confirmingDiscard) {
        DiscardChangesDialog(onConfirm = actions.onConfirmDiscard, onDismiss = actions.onDismissDiscard)
    }

    if (state.confirmingLogout) {
        AlertDialog(
            onDismissRequest = actions.onDismissLogout,
            title = { Text(stringResource(R.string.profile_logout_title)) },
            text = { Text(stringResource(R.string.profile_logout_message)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmLogout, modifier = Modifier.testTag("profile_logout_confirm")) {
                    Text(stringResource(R.string.profile_logout_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onDismissLogout, modifier = Modifier.testTag("profile_logout_cancel")) {
                    Text(stringResource(R.string.profile_cancel))
                }
            },
            modifier = Modifier.testTag("profile_logout_dialog"),
        )
    }
}

// El nombre se lee justo debajo: el avatar es decorativo.
@Composable
private fun ProfileAvatar(displayName: String?) {
    val initial = avatarInitial(displayName)
    Box(
        modifier = Modifier
            .size(88.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (initial != null) {
            Text(
                text = initial,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Person,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun EmailSection(email: EmailState, onRetry: () -> Unit) {
    Column(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.profile_email_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (email) {
            EmailState.Loading -> {
                val description = stringResource(R.string.profile_email_loading)
                CircularProgressIndicator(
                    modifier = Modifier
                        .size(24.dp)
                        .semantics { contentDescription = description }
                        .testTag("profile_email_loading"),
                    strokeWidth = 2.dp,
                )
            }
            is EmailState.Loaded -> Text(
                text = email.email,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag("profile_email"),
            )
            is EmailState.Unavailable -> {
                Text(
                    text = stringResource(email.messageRes()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("profile_email_unavailable"),
                )
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("profile_email_retry"),
                ) { Text(stringResource(R.string.profile_retry)) }
            }
        }
    }
}

@Composable
private fun ProfileActionRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
    inProgress: Boolean = false,
) {
    val contentColor = if (enabled) color else color.copy(alpha = DisabledAlpha)
    val progressDescription = stringResource(R.string.profile_logging_out)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = contentColor)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = contentColor,
            modifier = Modifier.weight(1f),
        )
        if (inProgress) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(20.dp)
                    .semantics { contentDescription = progressDescription }
                    .testTag("${tag}_progress"),
                strokeWidth = 2.dp,
            )
        }
    }
}

private const val DisabledAlpha = 0.38f

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileContentPreview() {
    FamilyFinAIAppTheme {
        ProfileContent(ProfileUiState(displayName = "Rocío Plata", email = EmailState.Loaded("rocio@example.com")))
    }
}

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun ProfileContentOfflinePreview() {
    FamilyFinAIAppTheme {
        ProfileContent(ProfileUiState(displayName = "Rocío Plata", email = EmailState.Unavailable(offline = true)))
    }
}
