package com.rocioplata.familyfinaiapp.ui.movements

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
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.ui.transfers.TransferFormScreen
import com.rocioplata.familyfinaiapp.ui.transfers.TransferSubmitResult

/**
 * Lo que necesita «Nuevo movimiento» para ofrecer «Transferencia» (RF-01 de la 021): la familia activa y las demás de la
 * persona, y qué pasa al terminar.
 */
data class TransferAccess(
    val family: Family,
    val otherFamilies: List<Family>,
    val onSaved: (familyName: String, counterpartName: String) -> Unit,
    val onAlreadyRegistered: () -> Unit,
)

/**
 * Entrada con estado del formulario de [familyId]: "Nuevo movimiento" o, con [movementId], "Editar movimiento". [viewModelKey] debe incluir la sesión,
 * la familia y la apertura de la ruta (`main-<generación>-movement-form-<familia>-<apertura>`): así cada
 * apertura empieza con un formulario vacío y cambiar de familia o de usuario nunca reutiliza lo escrito.
 * [onClose] se llama al guardar, al descartar y al salir sin cambios.
 */
@Composable
fun MovementFormScreen(
    familyId: String,
    familyName: String,
    currency: String?,
    viewModelKey: String,
    onClose: () -> Unit,
    onInsufficientRole: () -> Unit,
    onCurrencyMismatch: () -> Unit,
    modifier: Modifier = Modifier,
    /** Tipo con el que empieza un alta (una tarjeta de categoría del dashboard lo elige; por defecto, gasto). */
    initialType: MovementType = MovementType.EXPENSE,
    /** Categoría con la que empieza un alta; si no está disponible al cargar, el formulario queda sin categoría. */
    initialCategoryId: String? = null,
    /** Movimiento que se edita; nulo para un alta. */
    movementId: String? = null,
    /** Se guardó una edición que movió el movimiento a otro mes: se vuelve al listado, no al detalle. */
    onMovedToAnotherMonth: () -> Unit = onClose,
    /** Revisión de una sugerencia de IA (015): valores iniciales, cómo se guarda y qué pasa al terminar. */
    prefill: MovementPrefill? = null,
    submit: (suspend (NewMovement) -> MovementSubmitResult)? = null,
    onSaved: () -> Unit = onClose,
    onGone: () -> Unit = onClose,
    onDiscardSuggestion: (() -> Unit)? = null,
    transferAccess: TransferAccess? = null,
    /** Cómo se guarda si la sugerencia se confirma como transferencia (RF-14 de la 021); nulo fuera de una revisión. */
    submitTransfer: (suspend (NewTransfer) -> TransferSubmitResult)? = null,
    /** Transferencia frecuente que falta (RF-20 de la 021): el alta empieza en su formulario. */
    frequentTransfer: Proposal.MissingTransfer? = null,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: MovementFormViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                MovementFormViewModel(
                    movements = container.movementsRepository,
                    categories = container.categoriesRepository,
                    paymentMethods = container.paymentMethodsRepository,
                    familyId = familyId,
                    currency = currency,
                    dates = container.movementDates,
                    onClose = onClose,
                    onInsufficientRole = onInsufficientRole,
                    onCurrencyMismatch = onCurrencyMismatch,
                    movementId = movementId,
                    onMovedToAnotherMonth = onMovedToAnotherMonth,
                    initialType = initialType,
                    initialCategoryId = initialCategoryId,
                    prefill = prefill,
                    submit = submit,
                    onSaved = onSaved,
                    onGone = onGone,
                    hasOtherFamilies = transferAccess?.otherFamilies?.isNotEmpty() == true,
                    frequentTransfer = frequentTransfer,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hasOtherFamilies = transferAccess?.otherFamilies?.isNotEmpty() == true
    LaunchedEffect(hasOtherFamilies) { viewModel.onOtherFamiliesChange(hasOtherFamilies) }

    val transfer = state.transfer
    if (transfer != null && transferAccess != null) {
        TransferFormScreen(
            access = transferAccess,
            entry = transfer,
            // Cada paso a «Transferencia» empieza desde lo escrito en ese momento.
            viewModelKey = "$viewModelKey-transfer-${transfer.entry}",
            onClose = onClose,
            onTypeChange = viewModel::onTransferLeave,
            onFamiliesOutdated = onInsufficientRole,
            modifier = modifier,
            submit = submitTransfer,
            onGone = onGone,
            onDiscardSuggestion = onDiscardSuggestion,
        )
        return
    }

    MovementFormContent(
        state = state,
        familyName = familyName,
        onClose = viewModel::requestClose,
        onTypeChange = viewModel::onTypeChange,
        onAmountChange = viewModel::onAmountChange,
        onAmountOperator = viewModel::onAmountOperator,
        onAmountFocusLost = viewModel::onAmountFocusLost,
        onTitleChange = viewModel::onTitleChange,
        onCategorySelect = viewModel::onCategorySelect,
        onTagSelect = viewModel::onTagSelect,
        onPaymentMethodSelect = viewModel::onPaymentMethodSelect,
        onToday = viewModel::onToday,
        onYesterday = viewModel::onYesterday,
        onDateSelect = viewModel::onDateSelect,
        onNoteChange = viewModel::onNoteChange,
        onSave = viewModel::save,
        onRetryOptions = viewModel::retryOptions,
        onConfirmDiscard = viewModel::confirmDiscard,
        onDismissDiscard = viewModel::dismissDiscard,
        onNoticeConsumed = viewModel::consumeNotice,
        modifier = modifier,
        onDiscardSuggestion = onDiscardSuggestion,
        onTransferSelect = viewModel::onTransferSelect,
    )
}
