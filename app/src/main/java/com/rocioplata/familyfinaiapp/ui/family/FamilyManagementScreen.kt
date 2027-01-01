package com.rocioplata.familyfinaiapp.ui.family

import androidx.compose.runtime.Composable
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
import com.rocioplata.familyfinaiapp.domain.auth.SessionState

/**
 * Entrada con estado de «Mi familia» de [familyId] (RF-03, RF-06 a RF-12). [viewModelKey] debe incluir la sesión y la
 * familia (`main-<generación>-family-<familia>`): así cambiar de familia o de usuario nunca reutiliza su estado.
 * [onInsufficientRole] avisa de que el backend rechazó una acción por rol o por no ser ya miembro (RF-22);
 * [onDeletionStarted] y [onDeletionRejected], de que se pide eliminar la familia y de que no se hizo (RF-09 de la 022).
 */
@Composable
fun FamilyManagementScreen(
    familyId: String,
    viewModelKey: String,
    onBack: () -> Unit,
    onInsufficientRole: () -> Unit,
    onDeletionStarted: (familyName: String) -> Unit,
    onDeletionRejected: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val session by container.sessionManager.state.collectAsStateWithLifecycle()
    val currentUserId = (session as? SessionState.SignedIn)?.userId
    val viewModel: FamilyManagementViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                FamilyManagementViewModel(
                    familyId = familyId,
                    currentUserId = currentUserId,
                    header = container.headerRepository,
                    members = container.membersRepository,
                    management = container.familyManagementRepository,
                    paymentMethods = container.paymentMethodsRepository,
                    connectivity = container.connectivityObserver,
                    onInsufficientRole = onInsufficientRole,
                    onDeletionStarted = onDeletionStarted,
                    onDeletionRejected = onDeletionRejected,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }

    FamilyManagementContent(
        state = state,
        onBack = onBack,
        onRetry = viewModel::retry,
        onChangeRole = viewModel::requestChangeRole,
        onRemove = viewModel::requestRemove,
        onLeave = viewModel::requestLeave,
        onConfirmAction = viewModel::confirmPendingAction,
        onDismissAction = viewModel::dismissPendingAction,
        onEventConsumed = viewModel::consumeEvent,
        onChangeCurrency = viewModel::changeCurrency,
        onRetryCurrency = viewModel::retryCurrency,
        invitations = InvitationActions(
            onInvite = viewModel::openInviteForm,
            onReinvite = viewModel::reinvite,
            onRevoke = viewModel::requestRevoke,
            onRemoveExpired = viewModel::removeExpired,
            onRetry = viewModel::retryInvitations,
            onEmailChange = viewModel::onInviteEmailChange,
            onRoleChange = viewModel::onInviteRoleChange,
            onSubmit = viewModel::submitInvite,
            onClose = viewModel::requestCloseInvite,
            onConfirmDiscard = viewModel::confirmDiscardInvite,
            onDismissDiscard = viewModel::dismissDiscardInvite,
        ),
        modifier = modifier,
        onSelectDefaultPaymentMethod = viewModel::onDefaultPaymentMethodSelected,
        onRetryDefaultPaymentMethod = viewModel::retryDefaultPaymentMethod,
        name = NameActions(
            onEdit = viewModel::openNameForm,
            onChange = viewModel::onNameChange,
            onSubmit = viewModel::submitName,
            onClose = viewModel::requestCloseName,
            onConfirmDiscard = viewModel::confirmDiscardName,
            onDismissDiscard = viewModel::dismissDiscardName,
        ),
        deletion = DeletionActions(
            onRequest = viewModel::requestDelete,
            onRetryImpact = viewModel::retryImpact,
            onContinue = viewModel::continueDelete,
            onTextChange = viewModel::onDeletionTextChange,
            onConfirm = viewModel::confirmDelete,
            onClose = viewModel::closeDelete,
        ),
    )
}
