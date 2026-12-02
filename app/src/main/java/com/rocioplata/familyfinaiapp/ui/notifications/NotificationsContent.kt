package com.rocioplata.familyfinaiapp.ui.notifications

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.HighlightOff
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.ui.common.RoleBadge
import com.rocioplata.familyfinaiapp.ui.family.messageRes
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Acciones de «Notificaciones» que decide el ViewModel. */
data class NotificationsActions(
    val onAccept: (invitationId: String) -> Unit = {},
    val onDecline: (invitationId: String) -> Unit = {},
    val onConfirmDecline: () -> Unit = {},
    val onDismissDecline: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onRowClick: (id: String) -> Unit = {},
    val onMarkAllRead: () -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onRetryLoadMore: () -> Unit = {},
)

/**
 * «Notificaciones» a pantalla completa (RF-01 a RF-07): invitaciones recibidas con «Aceptar» y «Rechazar» mientras estén
 * pendientes, y las respuestas a las enviadas. Sin estado: [onSwitchFamily] la llama el aviso «Cambiar a esta familia»
 * tras aceptar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsContent(
    state: NotificationsUiState,
    onBack: () -> Unit,
    onSwitchFamily: (familyId: String) -> Unit,
    onEventConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    actions: NotificationsActions = NotificationsActions(),
) {
    BackHandler(onBack = onBack)
    val snackbar = remember { SnackbarHostState() }
    val event = state.event
    val eventText = when (event) {
        is NotificationsEvent.Accepted -> stringResource(R.string.notifications_accepted, event.familyName)
        NotificationsEvent.Declined -> stringResource(R.string.notifications_declined)
        is NotificationsEvent.RespondFailed -> stringResource(event.failure.messageRes())
        is NotificationsEvent.Failed -> stringResource(event.failure.messageRes())
        null -> null
    }
    val switchLabel = stringResource(R.string.notifications_switch)
    LaunchedEffect(event) {
        if (eventText != null) {
            if (event is NotificationsEvent.Accepted) {
                val result = snackbar.showSnackbar(eventText, actionLabel = switchLabel, duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) onSwitchFamily(event.familyId)
            } else {
                snackbar.showSnackbar(eventText)
            }
            onEventConsumed()
        }
    }

    Scaffold(
        modifier = modifier.testTag("notifications_screen"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.notifications_title), modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("family_route_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.family_back_description),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).fillMaxSize()) {
            if (state.isRefreshing) {
                val description = stringResource(R.string.notifications_loading)
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = description }.testTag("notifications_refreshing"),
                )
            }
            when (val section = state.section) {
                NotificationsSection.Loading -> {
                    val description = stringResource(R.string.notifications_loading)
                    CenterBox {
                        CircularProgressIndicator(
                            modifier = Modifier.semantics { contentDescription = description }.testTag("notifications_loading"),
                        )
                    }
                }
                is NotificationsSection.Error -> CenterBox {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = stringResource(section.failure.messageRes()),
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("notifications_error"),
                        )
                        OutlinedButton(
                            onClick = actions.onRetry,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("notifications_retry"),
                        ) { Text(stringResource(R.string.notifications_retry)) }
                    }
                }
                NotificationsSection.Empty -> CenterBox {
                    Column(
                        modifier = Modifier.testTag("notifications_empty"),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsNone,
                            contentDescription = null,
                            modifier = Modifier.size(48.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = stringResource(R.string.notifications_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = stringResource(R.string.notifications_empty_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                is NotificationsSection.Content -> NotificationsList(section, state, actions)
            }
        }
    }

    state.pendingDecline?.let { row ->
        AlertDialog(
            onDismissRequest = actions.onDismissDecline,
            title = { Text(stringResource(R.string.notifications_decline_title, row.familyName)) },
            text = { Text(stringResource(R.string.notifications_decline_message)) },
            confirmButton = {
                TextButton(
                    onClick = actions.onConfirmDecline,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("notifications_decline_confirm"),
                ) { Text(stringResource(R.string.notifications_decline_confirm)) }
            },
            dismissButton = {
                TextButton(
                    onClick = actions.onDismissDecline,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("notifications_decline_cancel"),
                ) { Text(stringResource(R.string.family_manage_dialog_cancel)) }
            },
            modifier = Modifier.testTag("notifications_decline_dialog"),
        )
    }
}

@Composable
private fun NotificationsList(
    section: NotificationsSection.Content,
    state: NotificationsUiState,
    actions: NotificationsActions,
) {
    // Solo las respuestas se marcan; las invitaciones pendientes no (RF-05).
    val hasUnreadResponses = section.rows.any { it is ResponseRow && !it.isRead }
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("notifications_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (hasUnreadResponses || state.isMarkingAll) {
            item(key = "mark_all") {
                val busyDescription = stringResource(R.string.notifications_marking_all)
                TextButton(
                    onClick = actions.onMarkAllRead,
                    enabled = !state.isMarkingAll && !state.isBusy,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("notifications_mark_all"),
                ) {
                    if (state.isMarkingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp).semantics { contentDescription = busyDescription },
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(stringResource(R.string.notifications_mark_all))
                    }
                }
            }
        }
        items(section.rows, key = { it.id }) { row ->
            when (row) {
                is InvitationRow -> InvitationCard(row, enabled = !state.isBusy && !state.isMarkingAll, busy = state.busyId == row.id, actions = actions)
                is ResponseRow -> ResponseCard(row, onClick = { actions.onRowClick(row.id) })
            }
        }
        if (section.nextOffset != null || section.isLoadingMore || section.loadMoreFailure != null) {
            item(key = "footer") { ListFooter(section, actions) }
        }
    }
}

@Composable
private fun ListFooter(section: NotificationsSection.Content, actions: NotificationsActions) {
    // El pie aparece al llegar al final: pide la página siguiente una vez; si falla, espera «Reintentar».
    if (!section.isLoadingMore && section.loadMoreFailure == null) {
        LaunchedEffect(section.nextOffset) { actions.onLoadMore() }
    }
    Box(modifier = Modifier.fillMaxWidth().padding(8.dp).testTag("notifications_footer"), contentAlignment = Alignment.Center) {
        when {
            section.loadMoreFailure != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.notifications_load_more_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
                OutlinedButton(
                    onClick = actions.onRetryLoadMore,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("notifications_load_more_retry"),
                ) { Text(stringResource(R.string.notifications_retry)) }
            }
            else -> {
                val description = stringResource(R.string.notifications_load_more_loading)
                CircularProgressIndicator(
                    modifier = Modifier.size(24.dp).semantics { contentDescription = description }.testTag("notifications_load_more_loading"),
                    strokeWidth = 2.dp,
                )
            }
        }
    }
}

@Composable
private fun CenterBox(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Marca de leída: texto («Sin leer») más un punto, para que no dependa solo del color (RF-02). */
@Composable
private fun ReadMarker(isRead: Boolean, rowId: String) {
    if (isRead) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(
            imageVector = Icons.Filled.Circle,
            contentDescription = null,
            modifier = Modifier.size(8.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.notifications_state_unread),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.testTag("notification_unread_$rowId"),
        )
    }
}

@Composable
private fun stateLabel(isRead: Boolean) =
    stringResource(if (isRead) R.string.notifications_state_read else R.string.notifications_state_unread)

@Composable
private fun ResponseCard(row: ResponseRow, onClick: () -> Unit) {
    val date = remember(row.createdAt) { dateFormatter().format(row.createdAt) }
    val who = row.responderName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.notifications_response_unknown_person)
    val text = stringResource(
        if (row.accepted) R.string.notifications_response_accepted else R.string.notifications_response_declined,
        who,
        row.familyName,
    )
    val state = stateLabel(row.isRead)
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("notification_card_${row.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier
                .then(if (row.isRead) Modifier else Modifier.clickable(onClick = onClick))
                .heightIn(min = 48.dp)
                .padding(16.dp)
                .semantics(mergeDescendants = true) { stateDescription = state },
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = if (row.accepted) Icons.Outlined.CheckCircleOutline else Icons.Outlined.HighlightOff,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (row.isRead) FontWeight.Normal else FontWeight.SemiBold,
                    modifier = Modifier.testTag("notification_text_${row.id}"),
                )
                Text(
                    text = date,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ReadMarker(row.isRead, row.id)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InvitationCard(
    row: InvitationRow,
    enabled: Boolean,
    busy: Boolean,
    actions: NotificationsActions,
) {
    val roleLabel = stringResource(if (row.role == FamilyRole.OWNER) R.string.role_owner else R.string.role_member)
    val date = remember(row.expiresAt) { dateFormatter().format(row.expiresAt) }
    val inviter = row.invitedByName?.takeIf { it.isNotBlank() }
    val acceptDescription = stringResource(R.string.notifications_accept_description, row.familyName)
    val declineDescription = stringResource(R.string.notifications_decline_description, row.familyName)
    val busyDescription = stringResource(R.string.notifications_busy)
    val state = stateLabel(row.isRead)
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("invitation_card_${row.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(
                modifier = Modifier.semantics(mergeDescendants = true) { stateDescription = state },
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.MailOutline,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = row.familyName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("invitation_family_${row.id}"),
                    )
                }
                Text(
                    text = if (inviter != null) stringResource(R.string.notifications_invited_by, inviter) else stringResource(R.string.notifications_invited_by_unknown),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("invitation_by_${row.id}"),
                )
                FlowRow(
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    RoleBadge(row.role, roleLabel, modifier = Modifier.testTag("invitation_role_${row.id}"))
                    Text(
                        text = stringResource(R.string.notifications_expires, date),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("invitation_expiry_${row.id}"),
                    )
                }
                if (!row.canRespond) {
                    Text(
                        text = stringResource(row.state.outcomeRes()),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("invitation_outcome_${row.id}"),
                    )
                }
                ReadMarker(row.isRead, row.id)
            }
            if (row.canRespond) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = { actions.onAccept(row.id) },
                        enabled = enabled,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = acceptDescription }
                            .testTag("invitation_accept_${row.id}"),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp).semantics { contentDescription = busyDescription },
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Text(stringResource(R.string.notifications_accept))
                        }
                    }
                    TextButton(
                        onClick = { actions.onDecline(row.id) },
                        enabled = enabled,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .semantics { contentDescription = declineDescription }
                            .testTag("invitation_decline_${row.id}"),
                    ) { Text(stringResource(R.string.notifications_decline)) }
                }
            }
        }
    }
}

private fun InvitationState.outcomeRes(): Int = when (this) {
    InvitationState.ACCEPTED -> R.string.notifications_invitation_accepted
    InvitationState.DECLINED -> R.string.notifications_invitation_declined
    InvitationState.REVOKED -> R.string.notifications_invitation_revoked
    InvitationState.EXPIRED, InvitationState.PENDING -> R.string.notifications_invitation_expired
}

// La fecha con el formato y la zona del dispositivo; `FormatStyle.MEDIUM` da «29 nov 2026» en español.
private fun dateFormatter(): DateTimeFormatter =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(Locale.getDefault()).withZone(ZoneId.systemDefault())

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun NotificationsContentPreview() {
    FamilyFinAIAppTheme {
        NotificationsContent(
            state = NotificationsUiState(
                section = NotificationsSection.Content(
                    listOf(
                        InvitationRow(
                            "i-1", Instant.parse("2026-11-28T12:00:00Z"), false, "f-1", "Familia Gómez", "Carolina",
                            FamilyRole.OWNER, Instant.parse("2026-12-05T12:00:00Z"), InvitationState.PENDING,
                        ),
                        ResponseRow("n-1", Instant.parse("2026-11-27T12:00:00Z"), false, "f-2", "Departamento", "Luis", true),
                        ResponseRow("n-2", Instant.parse("2026-11-26T12:00:00Z"), true, "f-2", "Departamento", null, false),
                    ),
                ),
            ),
            onBack = {},
            onSwitchFamily = {},
            onEventConsumed = {},
        )
    }
}
