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
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.rocioplata.familyfinaiapp.ui.common.ReceiptPhotoDialog
import com.rocioplata.familyfinaiapp.ui.common.ReceiptThumbnail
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
    /** Recibo (017): cámara, galería, sugerir con la foto, quitarla y reintentar tras un fallo de conexión o servicio. */
    val onTakePhoto: () -> Unit = {},
    val onPickFromGallery: () -> Unit = {},
    val onSuggestReceipt: () -> Unit = {},
    val onRemoveReceipt: () -> Unit = {},
    val onRetryReceipt: () -> Unit = {},
)

/**
 * «Escribir con IA» sin estado propio (RF-02, RF-03). Con una revisión abierta muestra [review] (el formulario de la 007
 * en modo sugerencia), que gestiona su propio atrás; la confirmación de descartar la sugerencia y los avisos son de esta
 * pantalla. Con [dictationAvailable] el campo tiene el botón «Dictar» y el aviso de privacidad habla de la voz (016).
 * «Recibo» ofrece «Tomar foto» solo con [cameraAvailable] y siempre «Elegir de la galería» (017).
 */
@Composable
fun AiTextContent(
    state: AiTextUiState,
    actions: AiTextActions,
    review: @Composable (AiReviewing) -> Unit,
    modifier: Modifier = Modifier,
    dictationAvailable: Boolean = false,
    cameraAvailable: Boolean = false,
) {
    val snackbar = remember { SnackbarHostState() }
    val notice = state.notice
    val message = notice?.let { stringResource(it.messageRes()) }
    val retryLabel = stringResource(R.string.ai_receipt_retry)
    LaunchedEffect(notice) {
        // Se marca leído después de mostrarlo: si cambiara antes, el efecto se cancelaría con el aviso a medias.
        if (message != null) {
            val canRetry = (notice as? AiTextNotice.Failure)?.canRetryReceipt == true
            val result = if (canRetry) {
                snackbar.showSnackbar(message, actionLabel = retryLabel, duration = SnackbarDuration.Long)
            } else {
                snackbar.showSnackbar(message)
            }
            actions.onNoticeConsumed()
            if (result == SnackbarResult.ActionPerformed) actions.onRetryReceipt()
        }
    }

    val reviewing = state.reviewing
    when {
        reviewing != null -> Box(modifier.fillMaxSize()) {
            review(reviewing)
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).imePadding())
        }
        state.isOpeningSuggestion -> Opening(modifier)
        else -> TextScreen(state, actions, snackbar, dictationAvailable, cameraAvailable, modifier)
    }

    if (state.confirmingExit) {
        // Lo que se pierde: lo escrito, la foto del recibo o las dos cosas (CA-12 de la 017).
        val hasPhoto = state.receipt != null || state.isPreparingReceipt
        val hasText = state.text.isNotBlank()
        ConfirmDialog(
            title = when {
                hasPhoto && hasText -> R.string.ai_text_exit_title_both
                hasPhoto -> R.string.ai_text_exit_title_photo
                else -> R.string.ai_text_exit_title
            },
            message = when {
                hasPhoto && hasText -> R.string.ai_text_exit_message_both
                hasPhoto -> R.string.ai_text_exit_message_photo
                else -> R.string.ai_text_exit_message
            },
            confirm = R.string.ai_text_exit_confirm,
            dismiss = if (hasPhoto) R.string.ai_text_exit_dismiss_photo else R.string.ai_text_exit_dismiss,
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
    cameraAvailable: Boolean,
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
            ReceiptSection(state, actions, cameraAvailable)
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
    val content: @Composable RowScope.() -> Unit = {
        if (state.isSuggesting && !state.isSuggestingReceipt) {
            ProgressLabel(R.string.ai_text_suggesting)
        } else {
            Text(stringResource(R.string.ai_text_suggest))
        }
    }
    val buttonModifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_text_suggest")
    // Con una foto en vista previa, el botón principal es «Sugerir desde el recibo».
    if (state.receipt != null) {
        OutlinedButton(onClick = onSuggest, enabled = state.canSuggest, modifier = buttonModifier, content = content)
    } else {
        Button(onClick = onSuggest, enabled = state.canSuggest, modifier = buttonModifier, content = content)
    }
}

@Composable
private fun ProgressLabel(text: Int) {
    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
    Text(
        stringResource(text),
        modifier = Modifier.padding(start = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
}

/**
 * «Recibo» (RF-01, RF-02, RF-10 de la 017): sin foto, el botón con su menú; con foto, la tarjeta de vista previa con
 * «Sugerir desde el recibo», «Cambiar foto» (abre el mismo menú) y «Quitar». Debajo, siempre, el aviso de privacidad.
 */
@Composable
private fun ReceiptSection(state: AiTextUiState, actions: AiTextActions, cameraAvailable: Boolean) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val receipt = state.receipt
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (receipt == null) {
            Box {
                OutlinedButton(
                    onClick = { menuOpen = true },
                    enabled = state.canChooseReceipt,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_receipt_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null)
                    Text(stringResource(R.string.ai_receipt_button), modifier = Modifier.padding(start = 8.dp))
                }
                ReceiptMenu(menuOpen, cameraAvailable, actions, onDismiss = { menuOpen = false })
            }
        } else {
            ReceiptPreview(receipt, state, actions, onChange = { menuOpen = true }) {
                ReceiptMenu(menuOpen, cameraAvailable, actions, onDismiss = { menuOpen = false })
            }
        }
        if (state.isPreparingReceipt) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.heightIn(min = 48.dp).testTag("ai_receipt_preparing"),
            ) { ProgressLabel(R.string.ai_receipt_preparing) }
        }
        Text(
            text = stringResource(R.string.ai_receipt_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("ai_receipt_privacy"),
        )
    }
}

@Composable
private fun ReceiptMenu(expanded: Boolean, cameraAvailable: Boolean, actions: AiTextActions, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss, modifier = Modifier.testTag("ai_receipt_menu")) {
        if (cameraAvailable) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ai_receipt_take_photo)) },
                leadingIcon = { Icon(Icons.Filled.PhotoCamera, contentDescription = null) },
                onClick = {
                    onDismiss()
                    actions.onTakePhoto()
                },
                modifier = Modifier.testTag("ai_receipt_take_photo"),
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.ai_receipt_pick_gallery)) },
            leadingIcon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = null) },
            onClick = {
                onDismiss()
                actions.onPickFromGallery()
            },
            modifier = Modifier.testTag("ai_receipt_pick_gallery"),
        )
    }
}

@Composable
private fun ReceiptPreview(
    receipt: ReceiptDraft,
    state: AiTextUiState,
    actions: AiTextActions,
    onChange: () -> Unit,
    changeMenu: @Composable () -> Unit,
) {
    var enlarged by rememberSaveable(receipt.id) { mutableStateOf(false) }
    OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("ai_receipt_preview")) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                key(receipt.id) {
                    ReceiptThumbnail(
                        image = receipt.image,
                        onClick = { enlarged = true },
                        size = 96.dp,
                        modifier = Modifier.testTag("ai_receipt_thumbnail"),
                    )
                }
                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                    // El menú se ancla a «Cambiar foto».
                    Box {
                        TextButton(
                            onClick = onChange,
                            enabled = state.canChooseReceipt,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("ai_receipt_change"),
                        ) { Text(stringResource(R.string.ai_receipt_change)) }
                        changeMenu()
                    }
                    TextButton(
                        onClick = actions.onRemoveReceipt,
                        enabled = !state.isSuggesting,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("ai_receipt_remove"),
                    ) { Text(stringResource(R.string.ai_receipt_remove)) }
                }
            }
            Button(
                onClick = actions.onSuggestReceipt,
                enabled = state.canSuggestReceipt,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_receipt_suggest"),
            ) {
                if (state.isSuggestingReceipt) {
                    ProgressLabel(R.string.ai_receipt_suggesting)
                } else {
                    Text(stringResource(R.string.ai_receipt_suggest))
                }
            }
            if (state.usage.isExhausted) {
                // Motivo de que «Sugerir desde el recibo» esté desactivado (RF-04); «Registrar a mano» sigue debajo.
                Text(
                    text = usageText(state.usage),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("ai_receipt_exhausted"),
                )
            }
        }
    }
    if (enlarged) ReceiptPhotoDialog(receipt.image, onDismiss = { enlarged = false })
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
