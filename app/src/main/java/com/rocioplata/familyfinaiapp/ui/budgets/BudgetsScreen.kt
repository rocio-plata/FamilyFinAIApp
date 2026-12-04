package com.rocioplata.familyfinaiapp.ui.budgets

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

/**
 * Entrada con estado de la pestaña «Presupuestos» de [familyId]. [viewModelKey] debe incluir la sesión, la familia,
 * las veces que cambió la familia activa y la moneda: así el mes se conserva al girar la pantalla, al pasar a segundo
 * plano y al cambiar de pestaña, y cambiar de familia o de usuario empieza en el mes en curso.
 */
@Composable
fun BudgetsScreen(
    familyId: String,
    currency: String?,
    viewModelKey: String,
    onInsufficientRole: () -> Unit,
    onCurrencyMismatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: BudgetsViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                BudgetsViewModel(
                    budgets = container.budgetsRepository,
                    movements = container.movementsRepository,
                    categories = container.categoriesRepository,
                    familyId = familyId,
                    currency = currency,
                    dates = container.movementDates,
                    connectivity = container.connectivityObserver,
                    onInsufficientRole = onInsufficientRole,
                    onCurrencyMismatch = onCurrencyMismatch,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }

    BudgetsContent(
        state = state,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onCurrentMonth = viewModel::goToCurrentMonth,
        onRetry = viewModel::retry,
        onCreate = viewModel::openCreate,
        onChange = viewModel::openChange,
        formActions = viewModel.formActions(),
        onNoticeShown = viewModel::consumeNotice,
        onCopyPrevious = viewModel::copyPreviousMonth,
        modifier = modifier,
    )
}

internal fun BudgetsViewModel.formActions() = BudgetFormActions(
    onCategorySelected = ::onCategorySelected,
    onAmountChange = ::onAmountChange,
    onSave = ::save,
    onCloseRequest = ::requestCloseForm,
    onConfirmDiscard = ::confirmDiscard,
    onDismissDiscard = ::dismissDiscard,
    onRequestRemoval = ::requestRemoval,
    onConfirmRemoval = ::confirmRemoval,
    onDismissRemoval = ::dismissRemoval,
)
