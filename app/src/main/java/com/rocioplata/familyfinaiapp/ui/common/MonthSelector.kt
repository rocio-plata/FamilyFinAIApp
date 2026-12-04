package com.rocioplata.familyfinaiapp.ui.common

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth
import java.time.YearMonth

/**
 * Selector de mes de Inicio, «Presupuestos» y «Reportes»: anterior, mes mostrado, siguiente y «Mes actual». [tagPrefix]
 * distingue los `testTag` de cada pantalla.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MonthSelector(
    month: YearMonth,
    canGoNext: Boolean,
    isCurrentMonth: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    /** Nulo para no ofrecer «Mes actual». */
    onCurrentMonth: (() -> Unit)?,
    tagPrefix: String,
    modifier: Modifier = Modifier,
    @StringRes previousDescription: Int = R.string.dashboard_month_previous,
    @StringRes nextDescription: Int = R.string.dashboard_month_next,
) {
    // Con texto grande o poco ancho, «Mes actual» pasa a la línea de abajo en lugar de cortarse.
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPreviousMonth, modifier = Modifier.testTag("${tagPrefix}_previous_month")) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(previousDescription))
                }
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = formatMonth(month),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 8.dp).testTag("${tagPrefix}_month_label"),
                )
                IconButton(
                    onClick = onNextMonth,
                    enabled = canGoNext,
                    modifier = Modifier.testTag("${tagPrefix}_next_month"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(nextDescription))
                }
            }
        }
        if (onCurrentMonth != null) {
            OutlinedButton(
                onClick = onCurrentMonth,
                enabled = !isCurrentMonth,
                modifier = Modifier.heightIn(min = 48.dp).testTag("${tagPrefix}_current_month"),
            ) {
                Text(stringResource(R.string.dashboard_current_month))
            }
        }
    }
}
