package com.rocioplata.familyfinaiapp.ui.assistant

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rocioplata.familyfinaiapp.FamilyFinApp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.ui.ai.isSpeechRecognitionAvailable
import com.rocioplata.familyfinaiapp.ui.ai.rememberDictateAction

/**
 * Entrada con estado del chat del Asistente (RF-05 a RF-14). [viewModelKey] lleva la sesión, la familia y la apertura de
 * la ruta (`main-<generación>-assistant-<familia>-<managementRouteInstance>`): cada apertura empieza vacía y salir pierde
 * la conversación sin preguntar (RF-10).
 */
@Composable
fun AssistantChatScreen(
    familyId: String,
    viewModelKey: String,
    onBack: () -> Unit,
    onInsufficientRole: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val container = (context.applicationContext as FamilyFinApp).container
    val viewModel: AssistantChatViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                AssistantChatViewModel(
                    assistant = container.assistantRepository,
                    aiSuggestions = container.aiSuggestionsRepository,
                    familyId = familyId,
                    dates = container.movementDates,
                    connectivity = container.connectivityObserver,
                    onInsufficientRole = onInsufficientRole,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Capacidad del dispositivo, no estado de la pantalla: se vuelve a consultar al volver a primer plano (RF-14).
    var dictationAvailable by remember { mutableStateOf(isSpeechRecognitionAvailable(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onStart()
        dictationAvailable = isSpeechRecognitionAvailable(context)
    }
    val dictate = rememberDictateAction(
        onResult = viewModel::onDictationResult,
        onUnavailable = { dictationAvailable = isSpeechRecognitionAvailable(context) },
        prompt = R.string.assistant_dictation_prompt,
    )

    AssistantChatContent(
        state = state,
        actions = AssistantChatActions(
            onBack = onBack,
            onInputChange = viewModel::onInputChange,
            onSend = viewModel::send,
            onExample = viewModel::onExample,
            onRetry = viewModel::retry,
            onNoticeConsumed = viewModel::consumeNotice,
            onDictate = dictate,
        ),
        modifier = modifier,
        dictationAvailable = dictationAvailable,
    )
}
