package com.rocioplata.familyfinaiapp.ui.transfers

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rocioplata.familyfinaiapp.FamilyFinApp
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.ui.movements.MovementDraft
import com.rocioplata.familyfinaiapp.ui.movements.TransferAccess
import com.rocioplata.familyfinaiapp.ui.movements.TransferEntry

/**
 * Entrada con estado del formulario de transferencia; la muestra «Nuevo movimiento» al elegir ese tipo, o la revisión de una
 * sugerencia de IA con [submit], que la confirma (021).
 */
@Composable
fun TransferFormScreen(
    access: TransferAccess,
    entry: TransferEntry,
    viewModelKey: String,
    onClose: () -> Unit,
    onTypeChange: (MovementDraft, MovementType) -> Unit,
    onFamiliesOutdated: () -> Unit,
    modifier: Modifier = Modifier,
    submit: (suspend (NewTransfer) -> TransferSubmitResult)? = null,
    onGone: () -> Unit = onClose,
    onDiscardSuggestion: (() -> Unit)? = null,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: TransferFormViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                TransferFormViewModel(
                    transfers = container.transfersRepository,
                    movements = container.movementsRepository,
                    categories = container.categoriesRepository,
                    paymentMethods = container.paymentMethodsRepository,
                    family = access.family,
                    otherFamilies = access.otherFamilies,
                    entry = entry,
                    dates = container.movementDates,
                    onSaved = { counterpartName -> access.onSaved(access.family.name, counterpartName) },
                    onAlreadyRegistered = access.onAlreadyRegistered,
                    onClose = onClose,
                    onTypeChange = onTypeChange,
                    onFamiliesOutdated = onFamiliesOutdated,
                    submit = submit,
                    onGone = onGone,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(access.otherFamilies) { viewModel.onOtherFamiliesChange(access.otherFamilies) }

    TransferFormContent(
        state = state,
        actions = viewModel.actions().copy(onDiscardSuggestion = onDiscardSuggestion),
        modifier = modifier,
    )
}

/**
 * Entrada con estado de la edición de una transferencia (RF-09 de la 021), abierta desde el detalle de la parte de [family].
 * [viewModelKey] debe incluir la sesión, la familia y la apertura de la ruta.
 */
@Composable
fun TransferEditScreen(
    family: Family,
    movementId: String,
    transferId: String,
    viewModelKey: String,
    onClose: () -> Unit,
    onMovedToAnotherMonth: () -> Unit,
    onFamiliesOutdated: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: TransferFormViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                TransferFormViewModel(
                    transfers = container.transfersRepository,
                    movements = container.movementsRepository,
                    categories = container.categoriesRepository,
                    paymentMethods = container.paymentMethodsRepository,
                    family = family,
                    otherFamilies = emptyList(),
                    entry = TransferEntry(transferId, entry = 1, MovementDraft.blank(container.movementDates.today())),
                    dates = container.movementDates,
                    onSaved = {},
                    onAlreadyRegistered = {},
                    onClose = onClose,
                    onTypeChange = { _, _ -> },
                    onFamiliesOutdated = onFamiliesOutdated,
                    editedMovementId = movementId,
                    onMovedToAnotherMonth = onMovedToAnotherMonth,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    TransferFormContent(state = state, actions = viewModel.actions(), modifier = modifier)
}

internal fun TransferFormViewModel.actions() = TransferFormActions(
    onClose = ::requestClose,
    onTypeSelect = ::onTypeSelect,
    onInvert = ::onInvert,
    onCounterpartSelect = ::onCounterpartSelect,
    onAmountChange = ::onAmountChange,
    onAmountOperator = ::onAmountOperator,
    onAmountFocusLost = ::onAmountFocusLost,
    onTitleChange = ::onTitleChange,
    onCategorySelect = ::onCategorySelect,
    onTagSelect = ::onTagSelect,
    onPaymentMethodSelect = ::onPaymentMethodSelect,
    onRetryOptions = ::retryOptions,
    onRetryLoad = ::retryLoad,
    onToday = ::onToday,
    onYesterday = ::onYesterday,
    onDateSelect = ::onDateSelect,
    onNoteChange = ::onNoteChange,
    onSave = ::save,
    onConfirmDiscard = ::confirmDiscard,
    onDismissDiscard = ::dismissDiscard,
    onNoticeConsumed = ::consumeNotice,
)
