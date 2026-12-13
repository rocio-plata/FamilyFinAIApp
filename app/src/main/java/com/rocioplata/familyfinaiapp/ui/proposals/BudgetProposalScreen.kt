package com.rocioplata.familyfinaiapp.ui.proposals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rocioplata.familyfinaiapp.FamilyFinApp
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal

/** Entrada con estado de la revisión de presupuestos propuestos (RF-10 de la 019). */
@Composable
fun BudgetProposalScreen(
    familyId: String,
    plan: Proposal.BudgetPlan,
    currency: String,
    viewModelKey: String,
    onDone: (created: Int, skipped: Int) -> Unit,
    onClose: () -> Unit,
    onInsufficientRole: () -> Unit,
    onCurrencyMismatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: BudgetProposalViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                BudgetProposalViewModel(
                    budgets = container.budgetsRepository,
                    familyId = familyId,
                    plan = plan,
                    currency = currency,
                    dates = container.movementDates,
                    onDone = onDone,
                    onClose = onClose,
                    onInsufficientRole = onInsufficientRole,
                    onCurrencyMismatch = onCurrencyMismatch,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    BudgetProposalContent(
        state = state,
        actions = BudgetProposalActions(
            onBack = viewModel::requestClose,
            onCheckedChange = viewModel::onCheckedChange,
            onAmountChange = viewModel::onAmountChange,
            onCreate = viewModel::create,
            onConfirmDiscard = viewModel::confirmDiscard,
            onDismissDiscard = viewModel::dismissDiscard,
            onNoticeConsumed = viewModel::consumeNotice,
        ),
        modifier = modifier,
    )
}
