package com.rocioplata.familyfinaiapp.ui.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.ai.AiReview

/** Acciones de «Escribir con IA». */
data class AiTextActions(
    val onTextChange: (String) -> Unit = {},
    val onSuggest: () -> Unit = {},
    val onManualEntry: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onConfirmExit: () -> Unit = {},
    val onDismissExit: () -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
    val onDismissDiscard: () -> Unit = {},
    val onNoticeConsumed: () -> Unit = {},
    /** Abre el diálogo de voz del sistema (016). */
    val onDictate: () -> Unit = {},
)

/**
 * «Escribir con IA» sin estado propio (RF-02, RF-03). Con una revisión abierta muestra [review] (el formulario de la 007
 * en modo sugerencia), que gestiona su propio atrás; la confirmación de descartar la sugerencia y los avisos son de esta
 * pantalla. Con [dictationAvailable] el campo tiene el botón «Dictar» y el aviso de privacidad habla de la voz (016).
 */
@Composable
fun AiTextContent(
    state: AiTextUiState,
    actions: AiTextActions,
    review: @Composable (AiReviewing) -> Unit,
    modifier: Modifier = Modifier,
    dictationAvailable: Boolean = false,
) {
    val snackbar = remember { SnackbarHostState() }
    val message = state.notice?.let { stringResource(it.messageRes()) }
    LaunchedEffect(state.notice) {
        // Se marca leído después de mostrarlo: si cambiara antes, el efecto se cancelaría con el aviso a medias.
        if (message != null) {
            snackbar.showSnackbar(message)
            actions.onNoticeConsumed()
        }
    }

    val reviewing = state.reviewing
    when {
        reviewing != null -> Box(modifier.fillMaxSize()) {
            review(reviewing)
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).imePadding())
        }
        state.isOpeningSuggestion -> Opening(modifier)
        else -> TextScreen(state, actions, snackbar, dictationAvailable, modifier)
    }

    if (state.confirmingExit) {
        ConfirmDialog(
            title = R.string.ai_text_exit_title,
            message = R.string.ai_text_exit_message,
            confirm = R.string.ai_text_exit_confirm,
            dismiss = R.string.ai_text_exit_dismiss,
            onConfirm = actions.onConfirmExit,
            onDismiss = actions.onDismissExit,
            tag = "ai_text_exit_dialog",
        )
    }
    if (state.confirmingDiscard) {
        ConfirmDialog(
            title = R.string.ai_discard_title,
            message = R.string.ai_discard_message,
            confirm = R.string.ai_discard_confirm,
            dismiss = R.string.ai_discard_dismiss,
            onConfirm = actions.onConfirmDiscard,
            onDismiss = actions.onDismissDiscard,
            tag = "ai_discard_dialog",
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextScreen(
    state: AiTextUiState,
    actions: AiTextActions,
    snackbar: SnackbarHostState,
    dictationAvailable: Boolean,
    modifier: Modifier,
) {
    BackHandler(onBack = actions.onClose)
    Scaffold(
        modifier = modifier.testTag("ai_text_screen"),
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.imePadding()) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ai_text_title)) },
                navigationIcon = {
                    IconButton(
                        onClick = actions.onClose,
                        enabled = !state.isSuggesting,
                        modifier = Modifier.testTag("ai_text_close"),
                    ) { Icon(Icons.Filled.Close, stringResource(R.string.ai_text_close_description)) }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            UsageLine(state.usage)
            TextField(state, actions.onTextChange, onDictate = actions.onDictate.takeIf { dictationAvailable })
            Text(
                text = stringResource(if (dictationAvailable) R.string.ai_text_privacy_with_voice else R.string.ai_text_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("ai_text_privacy"),
            )
            SuggestButton(state, actions.onSuggest)
            OutlinedButton(
                onClick = actions.onManualEntry,
                enabled = !state.isSuggesting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_text_manual"),
            ) { Text(stringResource(R.string.ai_text_manual)) }
        }
    }
}

@Composable
private fun UsageLine(usage: AiUsageState) {
    Text(
        text = usageText(usage),
        style = MaterialTheme.typography.bodyMedium,
        color = if (usage.isExhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("ai_text_usage"),
    )
}

@Composable
private fun TextField(state: AiTextUiState, onTextChange: (String) -> Unit, onDictate: (() -> Unit)?) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val max = AiReview.MAX_TEXT_LENGTH
    val counterDescription = pluralStringResource(R.plurals.ai_text_counter_description, max, state.length, max)
    OutlinedTextField(
        value = state.text,
        onValueChange = onTextChange,
        readOnly = state.isSuggesting,
        label = { Text(stringResource(R.string.ai_text_field_label)) },
        isError = state.isTooLong,
        minLines = 4,
        trailingIcon = onDictate?.let { dictate ->
            {
                // Área táctil de 48 dp (el IconButton de Material 3 mide 40); la descripción es lo que lee TalkBack (CA-10).
                IconButton(
                    onClick = dictate,
                    enabled = state.canDictate,
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag("ai_text_dictate"),
                ) { Icon(Icons.Filled.Mic, contentDescription = stringResource(R.string.ai_text_dictate)) }
            }
        },
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        supportingText = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = if (state.isTooLong) pluralStringResource(R.plurals.ai_text_too_long, max, max) else
                        stringResource(R.string.ai_text_example),
                    modifier = Modifier.weight(1f).testTag("ai_text_hint"),
                )
                Text(
                    text = stringResource(R.string.ai_text_counter, state.length, max),
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .semantics { contentDescription = counterDescription }
                        .testTag("ai_text_counter"),
                )
            }
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("ai_text_field"),
    )
}

@Composable
private fun SuggestButton(state: AiTextUiState, onSuggest: () -> Unit) {
    Button(
        onClick = onSuggest,
        enabled = state.canSuggest,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_text_suggest"),
    ) {
        if (state.isSuggesting) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(
                stringResource(R.string.ai_text_suggesting),
                modifier = Modifier.padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
            )
        } else {
            Text(stringResource(R.string.ai_text_suggest))
        }
    }
}

@Composable
private fun Opening(modifier: Modifier) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp).testTag("ai_text_opening"),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator()
        Text(
            stringResource(R.string.ai_text_opening),
            modifier = Modifier.padding(top = 16.dp),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ConfirmDialog(
    title: Int,
    message: Int,
    confirm: Int,
    dismiss: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    tag: String,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = { Text(stringResource(message)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("${tag}_confirm")) { Text(stringResource(confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("${tag}_dismiss")) { Text(stringResource(dismiss)) }
        },
        modifier = Modifier.testTag(tag),
    )
}
