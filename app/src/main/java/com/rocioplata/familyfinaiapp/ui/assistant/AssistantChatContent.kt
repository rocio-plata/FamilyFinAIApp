package com.rocioplata.familyfinaiapp.ui.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.ai.AiReview
import com.rocioplata.familyfinaiapp.ui.ai.isExhausted
import com.rocioplata.familyfinaiapp.ui.ai.usageText

/** Acciones del chat del Asistente. */
data class AssistantChatActions(
    val onBack: () -> Unit = {},
    val onInputChange: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onExample: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onNoticeConsumed: () -> Unit = {},
    /** Abre el diálogo de voz del sistema (RF-14). */
    val onDictate: () -> Unit = {},
)

/**
 * Chat del Asistente sin estado propio (RF-05 a RF-14): la cuota arriba, la conversación (o, vacía, la explicación, los
 * ejemplos y el aviso de servicio externo) y el campo abajo, sobre el teclado. El campo no pide el foco al abrir, para que
 * se lean primero la explicación y los ejemplos. Con [dictationAvailable] el campo tiene «Dictar».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantChatContent(
    state: AssistantChatUiState,
    actions: AssistantChatActions,
    modifier: Modifier = Modifier,
    dictationAvailable: Boolean = false,
    listState: LazyListState = rememberLazyListState(),
) {
    val snackbar = remember { SnackbarHostState() }
    val notice = state.notice
    val message = notice?.let { stringResource(it.messageRes()) }
    val retryLabel = stringResource(R.string.assistant_retry)
    LaunchedEffect(notice) {
        // Se marca leído después de mostrarlo: si cambiara antes, el efecto se cancelaría con el aviso a medias.
        if (message != null) {
            val canRetry = (notice as? AssistantChatNotice.Failure)?.canRetry == true
            val result = if (canRetry) {
                snackbar.showSnackbar(message, actionLabel = retryLabel, duration = SnackbarDuration.Long)
            } else {
                snackbar.showSnackbar(message)
            }
            actions.onNoticeConsumed()
            if (result == SnackbarResult.ActionPerformed) actions.onRetry()
        }
    }
    FollowLatest(state, listState)

    Scaffold(
        modifier = modifier.testTag("assistant_screen"),
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.imePadding()) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.assistant_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.testTag("assistant_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.assistant_back_description))
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding).imePadding()) {
            Text(
                text = usageText(state.usage, R.plurals.assistant_usage_remaining, R.plurals.assistant_usage_exhausted),
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.usage.isExhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("assistant_usage"),
            )
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().testTag("assistant_messages"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.messages.isEmpty()) {
                    item(key = "intro") { Intro(actions.onExample, enabled = !state.isWaiting, dictationAvailable) }
                }
                val lastAnswerId = state.messages.lastOrNull { it is ChatMessage.Assistant }?.id
                items(state.messages, key = { it.id }) { chatMessage ->
                    when (chatMessage) {
                        is ChatMessage.User -> UserBubble(chatMessage)
                        is ChatMessage.Assistant -> AnswerBubble(chatMessage, announce = chatMessage.id == lastAnswerId)
                    }
                }
                if (state.isWaiting) item(key = "thinking") { Thinking() }
            }
            InputRow(state, actions, dictationAvailable)
        }
    }
}

/**
 * Lleva la lista al último elemento cuando la conversación avanza: al enviar (pregunta e indicador «Pensando…») y al llegar
 * la respuesta, que sustituye al indicador sin cambiar el número de elementos; por eso el avance cuenta cada mensaje dos
 * veces más la espera. Lo ya seguido se guarda, así que al recrear la pantalla no se vuelve a desplazar y se conserva la
 * posición en la que estaba la persona; una pregunta que falla y vuelve al campo tampoco la mueve.
 */
@Composable
private fun FollowLatest(state: AssistantChatUiState, listState: LazyListState) {
    val waiting = if (state.isWaiting) 1 else 0
    val progress = state.messages.size * 2 + waiting
    var followed by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(progress) {
        // Con mensajes no hay introducción: el último elemento es la espera o el último mensaje.
        val last = state.messages.size + waiting - 1
        if (progress > followed && last >= 0) listState.animateScrollToItem(last)
        followed = progress
    }
}

@Composable
private fun Intro(onExample: (String) -> Unit, enabled: Boolean, dictationAvailable: Boolean) {
    Column(Modifier.fillMaxWidth().testTag("assistant_intro"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.assistant_intro), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.assistant_examples_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        val exampleLabel = stringResource(R.string.assistant_example_label)
        AssistantExamples.forEachIndexed { index, res ->
            val text = stringResource(res)
            OutlinedButton(
                onClick = { onExample(text) },
                enabled = enabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .semantics { contentDescription = "$exampleLabel: $text" }
                    .testTag("assistant_example_$index"),
            ) { Text(text, modifier = Modifier.fillMaxWidth()) }
        }
        Text(
            text = stringResource(if (dictationAvailable) R.string.assistant_privacy_with_voice else R.string.assistant_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("assistant_privacy"),
        )
    }
}

@Composable
private fun UserBubble(message: ChatMessage.User) {
    val description = stringResource(R.string.assistant_you_description, message.text)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .widthIn(max = 320.dp)
                // La etiqueta va antes de `clearAndSetSemantics`: lo que se declara después se descarta.
                .testTag("assistant_message_${message.id}")
                .clearAndSetSemantics { contentDescription = description },
        ) {
            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            )
        }
    }
}

/** La respuesta y sus cifras forman un solo nodo para TalkBack; la última se anuncia al llegar (CA-20). */
@Composable
private fun AnswerBubble(message: ChatMessage.Assistant, announce: Boolean) {
    val answer = message.answer
    val facts = answer.facts.map { it.label to factValueText(it) }
    val spoken = (listOf(answer.answer) + facts.map { (label, value) -> "$label: $value" }).joinToString(" ") { sentence(it) }
    val description = stringResource(R.string.assistant_answer_description, spoken)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("assistant_message_${message.id}")
            .clearAndSetSemantics {
                contentDescription = description
                if (announce) liveRegion = LiveRegionMode.Polite
            },
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(answer.answer, style = MaterialTheme.typography.bodyLarge)
            facts.forEachIndexed { index, (label, value) ->
                Column(Modifier.testTag("assistant_fact_${message.id}_$index")) {
                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** Termina en punto si no acaba ya en un signo de cierre, para que TalkBack haga la pausa sin leer «..». */
private fun sentence(text: String): String = text.trimEnd().let { if (it.lastOrNull() in SENTENCE_ENDS) it else "$it." }

private val SENTENCE_ENDS = setOf('.', '?', '!', '…')

@Composable
private fun Thinking() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            .testTag("assistant_thinking"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(stringResource(R.string.assistant_thinking), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun InputRow(state: AssistantChatUiState, actions: AssistantChatActions, dictationAvailable: Boolean) {
    val max = AiReview.MAX_TEXT_LENGTH
    val counterDescription = pluralStringResource(R.plurals.ai_text_counter_description, max, state.length, max)
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = state.input,
            onValueChange = actions.onInputChange,
            enabled = !state.isWaiting,
            label = { Text(stringResource(R.string.assistant_field_label)) },
            isError = state.isTooLong,
            maxLines = 5,
            trailingIcon = if (dictationAvailable) {
                {
                    // Área táctil de 48 dp (el IconButton de Material 3 mide 40); la descripción es lo que lee TalkBack.
                    IconButton(
                        onClick = actions.onDictate,
                        enabled = state.canDictate,
                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("assistant_dictate"),
                    ) { Icon(Icons.Filled.Mic, contentDescription = stringResource(R.string.ai_text_dictate)) }
                }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { actions.onSend() }),
            supportingText = {
                Row(Modifier.fillMaxWidth()) {
                    if (state.isTooLong) {
                        Text(pluralStringResource(R.plurals.ai_text_too_long, max, max), modifier = Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        text = stringResource(R.string.ai_text_counter, state.length, max),
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .semantics { contentDescription = counterDescription }
                            .testTag("assistant_counter"),
                    )
                }
            },
            modifier = Modifier.weight(1f).testTag("assistant_field"),
        )
        IconButton(
            onClick = actions.onSend,
            enabled = state.canSend,
            modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("assistant_send"),
        ) { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.assistant_send)) }
    }
}
