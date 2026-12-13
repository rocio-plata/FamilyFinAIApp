package com.rocioplata.familyfinaiapp.ui.proposals

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.ui.movements.formatDate
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.movements.messageRes

data class RecategorizeActions(
    val onBack: () -> Unit = {},
    val onCheckedChange: (movementId: String, checked: Boolean) -> Unit = { _, _ -> },
    val onMove: () -> Unit = {},
    val onNoticeConsumed: () -> Unit = {},
)

/** «Mover» de una propuesta de ordenar categorías (RF-13 de la 019). Sin estado propio. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecategorizeContent(
    state: RecategorizeUiState,
    actions: RecategorizeActions,
    modifier: Modifier = Modifier,
    /** Etiqueta con la que se moverán, si la hay. */
    targetTagName: String? = null,
) {
    BackHandler(onBack = actions.onBack)
    val snackbar = remember { SnackbarHostState() }
    val noticeText = state.notice?.let { notice ->
        when (notice) {
            RecategorizeNotice.Offline -> stringResource(MovementFailure.Offline.messageRes())
            RecategorizeNotice.TargetUnavailable -> stringResource(R.string.proposal_recategorize_target_unavailable, state.target.name)
            is RecategorizeNotice.Failed -> stringResource(notice.failure.messageRes())
        }
    }
    // Como en `MainScreen`: confirmar el aviso cambia `state.notice` y cancelaría el efecto que lo muestra, así que el
    // texto se guarda aparte y se muestra en otro efecto.
    var pendingMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.notice) {
        if (noticeText != null) {
            pendingMessage = noticeText
            actions.onNoticeConsumed()
        }
    }
    LaunchedEffect(pendingMessage) {
        val message = pendingMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        pendingMessage = null
    }
    Scaffold(
        modifier = modifier.testTag("proposal_recategorize_screen"),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.proposal_recategorize_title, state.title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack, modifier = Modifier.testTag("proposal_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.proposal_back_description),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { MoveBar(state, actions.onMove) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding).testTag("proposal_recategorize_list"),
            contentPadding = PaddingValues(vertical = 8.dp),
        ) {
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (targetTagName != null) {
                            stringResource(R.string.proposal_recategorize_intro_tag, state.title, state.target.name, targetTagName)
                        } else {
                            stringResource(R.string.proposal_recategorize_intro, state.title, state.target.name)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (!state.targetAvailable) {
                        Text(
                            stringResource(R.string.proposal_recategorize_target_unavailable, state.target.name),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("proposal_recategorize_target_unavailable"),
                        )
                    }
                }
            }
            items(state.rows, key = { it.movement.id }) { row ->
                MovementRow(row, enabled = !state.isMoving, onCheckedChange = actions.onCheckedChange)
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun MovementRow(row: RecategorizeRow, enabled: Boolean, onCheckedChange: (String, Boolean) -> Unit) {
    val id = row.movement.id
    val editable = enabled && !row.isSettled
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).testTag("proposal_move_$id")) {
        // La casilla se lee con el día, el monto y la categoría actual del movimiento.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(
                    value = row.checked,
                    enabled = editable,
                    role = Role.Checkbox,
                    onValueChange = { onCheckedChange(id, it) },
                )
                .testTag("proposal_move_check_$id"),
        ) {
            Checkbox(checked = row.checked, onCheckedChange = null, enabled = editable)
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(
                    R.string.proposal_recategorize_row,
                    formatDate(row.movement.date),
                    row.movement.amount.formatted(),
                    row.currentCategory?.name ?: stringResource(R.string.proposal_recategorize_unknown_category),
                ),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        val status = when (val result = row.result) {
            MoveResult.Moved -> stringResource(R.string.proposal_recategorize_moved)
            MoveResult.Gone -> stringResource(R.string.proposal_recategorize_gone)
            is MoveResult.Failed -> stringResource(R.string.proposal_recategorize_failed, stringResource(result.failure.messageRes()))
            null -> null
        }
        if (status != null) {
            Text(
                status,
                style = MaterialTheme.typography.bodyMedium,
                color = if (row.result is MoveResult.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                // El resultado de mover se anuncia (CA-15).
                modifier = Modifier
                    .padding(start = 60.dp, bottom = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("proposal_move_status_$id"),
            )
        }
    }
}

@Composable
private fun MoveBar(state: RecategorizeUiState, onMove: () -> Unit) {
    Surface(tonalElevation = 3.dp) {
        val moving = stringResource(R.string.proposal_recategorize_moving)
        Button(
            onClick = onMove,
            enabled = state.canMove,
            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 48.dp).testTag("proposal_recategorize_move"),
        ) {
            if (state.isMoving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp).semantics { contentDescription = moving },
                    strokeWidth = 2.dp,
                )
            } else {
                val res = if (state.isRetry) R.plurals.proposal_recategorize_retry else R.plurals.proposal_recategorize_move
                Text(pluralStringResource(res, state.pendingCount, state.pendingCount))
            }
        }
    }
}
