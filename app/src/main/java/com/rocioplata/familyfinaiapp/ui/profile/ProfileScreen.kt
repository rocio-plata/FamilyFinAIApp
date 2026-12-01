package com.rocioplata.familyfinaiapp.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rocioplata.familyfinaiapp.FamilyFinApp
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * Entrada con estado de «Perfil» (011). [viewModelKey] debe incluir la sesión y la apertura de la ruta
 * (`main-<generación>-profile-<instancia>`): cada apertura consulta el correo de nuevo y el estado sobrevive a recrear la
 * pantalla. El correo se vuelve a consultar al volver a primer plano y al recuperar la conexión. [onClose] cierra «Perfil».
 */
@Composable
fun ProfileScreen(
    viewModelKey: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: ProfileViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                ProfileViewModel(
                    profile = container.profileRepository,
                    header = container.headerRepository,
                    logout = container.sessionManager::logout,
                    onClose = onClose,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.reload() }
    LaunchedEffect(viewModel) {
        container.connectivityObserver.isOnline.drop(1).filter { it }.collect { viewModel.reload() }
    }

    ProfileContent(state = state, actions = viewModel.toActions(), modifier = modifier)
}

/** Une cada acción de «Perfil» con su ViewModel; también la usan los tests de UI. */
internal fun ProfileViewModel.toActions() = ProfileActions(
    onBack = ::back,
    onRetry = ::reload,
    onEditName = ::openEditName,
    onChangePassword = ::openChangePassword,
    onLogout = ::requestLogout,
    onConfirmLogout = ::confirmLogout,
    onDismissLogout = ::dismissLogout,
    onMessageConsumed = ::consumeMessage,
    onNameChange = ::onNameChange,
    onNameBlur = ::onNameBlur,
    onSaveName = ::saveName,
    onPasswordChange = ::onPasswordChange,
    onPasswordBlur = ::onPasswordBlur,
    onTogglePasswordVisibility = ::togglePasswordVisibility,
    onSavePassword = ::savePassword,
    onCloseForm = ::requestCloseForm,
    onConfirmDiscard = ::confirmDiscard,
    onDismissDiscard = ::dismissDiscard,
)
