package com.rocioplata.familyfinaiapp.ui.reports

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.ui.movements.dayGroups
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatted

/**
 * Los movimientos de un monto (RF-05), con las mismas filas que «Movimientos». Atrás (flecha o sistema) vuelve al
 * desglose; tocar una fila abre su detalle.
 */
@Composable
internal fun AmountMovements(
    list: ReportAmountList,
    state: ReportsUiState,
    listState: LazyListState,
    onClose: () -> Unit,
    onMovementClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onClose)
    val group = list.group
    val title = when (group) {
        null -> stringResource(state.type.reportTotalRes())
        else -> group.name ?: group.key.fallbackNameRes(state.grouping)?.let { stringResource(it) }.orEmpty()
    }
    val subtitle = listOfNotNull(group?.categoryName, formatMonth(state.month)).joinToString(" · ")
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("reports_amount_list"),
        state = listState,
        contentPadding = PaddingValues(16.dp),
    ) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("reports_amount_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.reports_amount_back))
                }
                Column(Modifier.weight(1f).padding(start = 8.dp).semantics(mergeDescendants = true) { heading() }) {
                    Text(title, style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = list.total.formatted(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("reports_amount_total"),
                    )
                }
            }
        }
        if (list.days.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = stringResource(R.string.reports_amount_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 32.dp).testTag("reports_amount_empty"),
                )
            }
        }
        dayGroups(list.days, onMovementClick)
    }
}
