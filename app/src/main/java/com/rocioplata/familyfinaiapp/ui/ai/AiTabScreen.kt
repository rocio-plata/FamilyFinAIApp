package com.rocioplata.familyfinaiapp.ui.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rocioplata.familyfinaiapp.FamilyFinApp
import kotlinx.coroutines.delay
import java.time.Instant

/**
 * Entrada con estado de la pestaña «IA» (RF-01, RF-03, RF-09). [viewModelKey] lleva la sesión, la familia y su instancia
 * activa (`main-<generación>-ai-tab-<familia>-<activeFamilyInstance>`), como las demás pestañas; [highlightsViewModelKey]
 * añade la moneda, como Presupuestos y Reportes, para «Lo destacado del mes» (018).
 */
@Composable
fun AiTabScreen(
    familyId: String,
    currency: String?,
    viewModelKey: String,
    highlightsViewModelKey: String,
    onOpenSuggestion: (suggestionId: String) -> Unit,
    onOpenMovement: (movementId: String) -> Unit,
    onInsufficientRole: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAssistant: (() -> Unit)? = null,
) {
    val container = (LocalContext.current.applicationContext as FamilyFinApp).container
    val viewModel: AiTabViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                AiTabViewModel(
                    repository = container.aiSuggestionsRepository,
                    familyId = familyId,
                    connectivity = container.connectivityObserver,
                    onInsufficientRole = onInsufficientRole,
                )
            }
        },
    )
    val highlightsViewModel: HighlightsViewModel = viewModel(
        key = highlightsViewModelKey,
        factory = viewModelFactory {
            initializer {
                HighlightsViewModel(
                    movements = container.movementsRepository,
                    categories = container.categoriesRepository,
                    budgets = container.budgetsRepository,
                    familyId = familyId,
                    currency = currency,
                    dates = container.movementDates,
                    connectivity = container.connectivityObserver,
                    onInsufficientRole = onInsufficientRole,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val highlights by highlightsViewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onStart()
        highlightsViewModel.onStart()
    }
    // El tiempo restante avanza mientras se mira la lista.
    val now by produceState(Instant.now()) {
        while (true) {
            delay(TICK_MS)
            value = Instant.now()
        }
    }

    AiTabContent(
        state = state,
        now = now,
        actions = AiTabActions(
            onOpen = onOpenSuggestion,
            onDiscard = viewModel::requestDiscard,
            onConfirmDiscard = viewModel::confirmDiscard,
            onDismissDiscard = viewModel::dismissDiscard,
            onRetry = viewModel::retry,
            onNoticeConsumed = viewModel::consumeNotice,
            onOpenMovement = onOpenMovement,
            onOpenAssistant = onOpenAssistant,
        ),
        modifier = modifier,
        highlights = highlights,
    )
}

private const val TICK_MS = 30_000L
