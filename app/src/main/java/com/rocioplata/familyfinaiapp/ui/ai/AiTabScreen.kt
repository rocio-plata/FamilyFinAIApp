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
 * activa (`main-<generación>-ai-tab-<familia>-<activeFamilyInstance>`), como las demás pestañas.
 */
@Composable
fun AiTabScreen(
    familyId: String,
    viewModelKey: String,
    onOpenSuggestion: (suggestionId: String) -> Unit,
    onInsufficientRole: () -> Unit,
    modifier: Modifier = Modifier,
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
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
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
        ),
        modifier = modifier,
    )
}

private const val TICK_MS = 30_000L
