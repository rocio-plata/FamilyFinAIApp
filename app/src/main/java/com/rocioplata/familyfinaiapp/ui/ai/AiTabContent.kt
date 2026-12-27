package com.rocioplata.familyfinaiapp.ui.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestedTransfer
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.ui.movements.formattedFor
import java.time.Instant

/** Acciones de la pestaña «IA». */
data class AiTabActions(
    val onOpen: (suggestionId: String) -> Unit = {},
    val onDiscard: (AiSuggestion) -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
    val onDismissDiscard: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onNoticeConsumed: () -> Unit = {},
    /** Toca el mayor gasto de «Lo destacado del mes» (018): abre su detalle. */
    val onOpenMovement: (movementId: String) -> Unit = {},
    /** «Preguntar al Asistente» (018); sin él, el botón no aparece. */
    val onOpenAssistant: (() -> Unit)? = null,
    /** Tarjetas de «Propuestas» (019). */
    val proposals: ProposalsActions = ProposalsActions(),
)

/**
 * Pestaña «IA» sin estado propio (RF-01, RF-03, RF-09): la cuota, «Lo destacado del mes» (018), las «Propuestas» (019),
 * el acceso al Asistente (018) y las pendientes, en una sola lista desplazable. [now] marca el tiempo restante de cada pendiente y oculta las que vencen
 * mientras se mira. El «+» lo pone la pantalla principal.
 */
@Composable
fun AiTabContent(
    state: AiTabUiState,
    now: Instant,
    actions: AiTabActions,
    modifier: Modifier = Modifier,
    highlights: HighlightsUiState? = null,
    proposals: ProposalsUiState? = null,
    familyNames: Map<String, String> = emptyMap(),
) {
    val snackbar = remember { SnackbarHostState() }
    val message = state.notice?.let { stringResource(it.messageRes()) }
    LaunchedEffect(state.notice) {
        if (message != null) {
            snackbar.showSnackbar(message)
            actions.onNoticeConsumed()
        }
    }

    Box(modifier.fillMaxSize().testTag("ai_tab")) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().testTag("ai_tab_list"),
            // Deja libre el «+» de la pantalla principal.
            contentPadding = PaddingValues(bottom = 88.dp),
        ) {
            item(key = "usage") {
                Text(
                    text = usageText(state.usage),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.usage.isExhausted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("ai_tab_usage"),
                )
            }
            if (highlights != null) highlightsSection(highlights, actions.onOpenMovement)
            if (proposals != null) proposalsSection(proposals, actions.proposals)
            actions.onOpenAssistant?.let { open ->
                item(key = "ask") {
                    FilledTonalButton(
                        onClick = open,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .heightIn(min = 48.dp)
                            .testTag("ai_tab_ask"),
                    ) { Text(stringResource(R.string.ai_tab_ask_assistant)) }
                }
            }
            item(key = "pending_title") {
                Text(
                    text = stringResource(R.string.ai_tab_pending_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).semantics { heading() },
                )
            }
            when (val pending = state.pending) {
                AiPendingState.Loading -> item(key = "pending_loading") {
                    Centered("ai_tab_loading") {
                        CircularProgressIndicator()
                        Text(stringResource(R.string.ai_tab_loading), modifier = Modifier.padding(top = 12.dp))
                    }
                }
                is AiPendingState.Error -> item(key = "pending_error") {
                    Centered("ai_tab_error") {
                        Text(
                            stringResource(
                                if (pending.failure == AiSuggestionFailure.Offline) R.string.ai_tab_error_offline
                                else R.string.ai_tab_error_generic,
                            ),
                        )
                        OutlinedButton(
                            onClick = actions.onRetry,
                            modifier = Modifier.padding(top = 12.dp).heightIn(min = 48.dp).testTag("ai_tab_retry"),
                        ) { Text(stringResource(R.string.ai_tab_retry)) }
                    }
                }
                AiPendingState.Empty -> item(key = "pending_empty") { Empty() }
                is AiPendingState.Content -> {
                    val visible = pending.suggestions.filter { it.expiresAt.isAfter(now) }
                    if (visible.isEmpty()) {
                        item(key = "pending_empty") { Empty() }
                    } else {
                        items(visible, key = { it.id }) { suggestion ->
                            PendingRow(suggestion, suggestionLabel(suggestion, familyNames), now, busy = state.busyId != null, actions)
                            HorizontalDivider()
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 80.dp))
    }

    state.confirmingDiscard?.let {
        AlertDialog(
            onDismissRequest = actions.onDismissDiscard,
            title = { Text(stringResource(R.string.ai_discard_title)) },
            text = { Text(stringResource(R.string.ai_discard_message)) },
            confirmButton = {
                TextButton(onClick = actions.onConfirmDiscard, modifier = Modifier.testTag("ai_tab_discard_confirm")) {
                    Text(stringResource(R.string.ai_discard_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = actions.onDismissDiscard, modifier = Modifier.testTag("ai_tab_discard_dismiss")) {
                    Text(stringResource(R.string.ai_discard_dismiss))
                }
            },
            modifier = Modifier.testTag("ai_tab_discard_dialog"),
        )
    }
}

@Composable
private fun PendingRow(suggestion: AiSuggestion, label: String, now: Instant, busy: Boolean, actions: AiTabActions) {
    val openLabel = stringResource(R.string.ai_tab_open_label)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy, onClickLabel = openLabel) { actions.onOpen(suggestion.id) }
            .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
            .testTag("ai_tab_row_${suggestion.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = suggestion.amount.formattedFor(suggestion.type),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                text = remainingText(suggestion.expiresAt, now),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = { actions.onDiscard(suggestion) },
            enabled = !busy,
            modifier = Modifier.testTag("ai_tab_discard_${suggestion.id}"),
        ) {
            Icon(Icons.Filled.Close, stringResource(R.string.ai_tab_discard_description, label))
        }
    }
}

/** «Transferencia a <familia>» (RF-17 de la 021), el texto escrito o «Recibo · <comercio>» (RF-08 de la 017). */
@Composable
private fun suggestionLabel(suggestion: AiSuggestion, familyNames: Map<String, String>): String {
    suggestion.transfer?.let { return suggestedTransferText(it, familyNames) }
    return when (val input = suggestion.input) {
        is SuggestionInput.Text -> input.rawText
        is SuggestionInput.Receipt -> stringResource(R.string.ai_tab_receipt_label, input.merchantName)
    }
}

/** Sin la otra familia elegida, o si ya no es de la persona, se dice «otra familia». */
@Composable
private fun suggestedTransferText(transfer: SuggestedTransfer, familyNames: Map<String, String>): String {
    val name = transfer.counterpartFamilyId?.let(familyNames::get) ?: stringResource(R.string.ai_tab_transfer_other_family)
    return stringResource(
        if (transfer.direction == TransferDirection.OUT) R.string.transfers_link_to else R.string.transfers_link_from,
        name,
    )
}

@Composable
private fun Empty() = Centered("ai_tab_empty") {
    Text(stringResource(R.string.ai_tab_empty), style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun Centered(tag: String, content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(24.dp).testTag(tag),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) { content() }
}

