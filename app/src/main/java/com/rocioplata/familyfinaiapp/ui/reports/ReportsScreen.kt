package com.rocioplata.familyfinaiapp.ui.reports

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
 * Entrada con estado de la pestaña «Reportes» de [familyId]. [viewModelKey] debe incluir la sesión, la familia, las
 * veces que cambió la familia activa y la moneda: así la selección se conserva al girar la pantalla y al cambiar de
 * pestaña, y cambiar de familia o de usuario empieza de nuevo.
 */
@Composable
fun ReportsScreen(
    familyId: String,
    currency: String?,
    currentUserId: String?,
    viewModelKey: String,
    onMovementClick: (String) -> Unit,
    onInsufficientRole: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: ReportsViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                ReportsViewModel(
                    movements = container.movementsRepository,
                    categories = container.categoriesRepository,
                    paymentMethods = container.paymentMethodsRepository,
                    members = container.membersRepository,
                    familyId = familyId,
                    currency = currency,
                    currentUserId = currentUserId,
                    dates = container.movementDates,
                    connectivity = container.connectivityObserver,
                    onInsufficientRole = onInsufficientRole,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }

    ReportsContent(
        state = state,
        onPreviousMonth = viewModel::previousMonth,
        onNextMonth = viewModel::nextMonth,
        onCurrentMonth = viewModel::goToCurrentMonth,
        onPreviousComparedMonth = viewModel::previousComparedMonth,
        onNextComparedMonth = viewModel::nextComparedMonth,
        onTrendRangeSelected = viewModel::selectTrendRange,
        onTypeSelected = viewModel::selectType,
        onGroupingSelected = viewModel::selectGrouping,
        onRetry = viewModel::retry,
        filterActions = ReportFilterActions(
            onOpen = viewModel::openFilters,
            onClose = viewModel::closeFilters,
            onClear = viewModel::clearFilters,
            onToggleCategory = viewModel::toggleCategory,
            onToggleTag = viewModel::toggleTag,
            onTogglePaymentMethod = viewModel::togglePaymentMethod,
        ),
        onOpenAmount = viewModel::openAmount,
        onCloseAmount = viewModel::closeAmount,
        onMovementClick = onMovementClick,
        listState = viewModel.reportListState,
        amountListState = viewModel.amountListState,
        modifier = modifier,
    )
}
