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

/** Entrada con estado de «Mover» en una propuesta de ordenar categorías (RF-13 de la 019). */
@Composable
fun RecategorizeScreen(
    familyId: String,
    proposal: Proposal.Recategorize,
    viewModelKey: String,
    onDone: (moved: Int) -> Unit,
    onClose: () -> Unit,
    onInsufficientRole: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: RecategorizeViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                RecategorizeViewModel(
                    movements = container.movementsRepository,
                    categories = container.categoriesRepository,
                    familyId = familyId,
                    proposal = proposal,
                    onDone = onDone,
                    onClose = onClose,
                    onInsufficientRole = onInsufficientRole,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RecategorizeContent(
        state = state,
        actions = RecategorizeActions(
            onBack = viewModel::requestClose,
            onCheckedChange = viewModel::onCheckedChange,
            onMove = viewModel::move,
            onNoticeConsumed = viewModel::consumeNotice,
        ),
        targetTagName = proposal.targetTagId?.let { id -> proposal.target.tags.firstOrNull { it.id == id }?.name },
        modifier = modifier,
    )
}
