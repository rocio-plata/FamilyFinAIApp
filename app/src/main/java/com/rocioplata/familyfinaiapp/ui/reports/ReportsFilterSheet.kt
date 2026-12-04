package com.rocioplata.familyfinaiapp.ui.reports

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.reports.FilterOption
import com.rocioplata.familyfinaiapp.domain.reports.ReportFilterOptions

/** Lo que la pantalla puede hacer con los filtros (RF-04). Un id nulo es «Sin etiqueta» o «Sin medio de pago». */
data class ReportFilterActions(
    val onOpen: () -> Unit = {},
    val onClose: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onToggleCategory: (String) -> Unit = {},
    val onToggleTag: (String?) -> Unit = {},
    val onTogglePaymentMethod: (String?) -> Unit = {},
)

/** El botón «Filtros» y, con alguno elegido, una ficha por cada uno (tocarla lo quita) y «Quitar filtros». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveFilters(options: ReportFilterOptions, enabled: Boolean, actions: ReportFilterActions) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = actions.onOpen,
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp).testTag("reports_filters"),
        ) {
            Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
            val count = options.selectedCount
            Text(
                text = if (count == 0) {
                    stringResource(R.string.reports_filters)
                } else {
                    stringResource(R.string.reports_filters_count, count)
                },
                modifier = Modifier.padding(start = 8.dp),
            )
        }
        options.categories.filter { it.isSelected }.forEach { option ->
            ActiveChip(option.label(R.string.reports_group_unavailable_category), "category_${option.id}") {
                option.id?.let(actions.onToggleCategory)
            }
        }
        options.tags.filter { it.isSelected }.forEach { option ->
            ActiveChip(option.label(R.string.reports_group_no_tag), "tag_${option.id}") {
                actions.onToggleTag(option.id)
            }
        }
        options.paymentMethods.filter { it.isSelected }.forEach { option ->
            ActiveChip(option.label(R.string.reports_group_no_payment_method), "method_${option.id}") {
                actions.onTogglePaymentMethod(option.id)
            }
        }
        if (options.selectedCount > 0) {
            TextButton(onClick = actions.onClear, modifier = Modifier.testTag("reports_filters_clear")) {
                Text(stringResource(R.string.reports_filters_clear))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveChip(label: String, tag: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label) },
        trailingIcon = {
            Icon(
                Icons.Filled.Close,
                contentDescription = stringResource(R.string.reports_filter_remove),
                modifier = Modifier.size(18.dp),
            )
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("reports_active_$tag"),
    )
}

/** Nombre del valor, con la categoría de una etiqueta; [noNameRes] para el que no tiene nombre. */
@Composable
private fun FilterOption.label(noNameRes: Int): String {
    val base = name ?: stringResource(noNameRes)
    return categoryName?.let { stringResource(R.string.reports_filter_tag_of_category, base, it) } ?: base
}

/** Hoja con las casillas de los tres filtros; atrás o tocar fuera la cierran y los cambios se aplican al instante. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportsFilterSheet(options: ReportFilterOptions, actions: ReportFilterActions) {
    ModalBottomSheet(
        onDismissRequest = actions.onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(Modifier.testTag("reports_filter_sheet")) {
            // La lista ocupa lo que queda: los botones siguen visibles con muchos valores o texto grande.
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                section(
                    titleRes = R.string.reports_grouping_category,
                    key = "category",
                    options = options.categories,
                    noNameRes = R.string.reports_group_unavailable_category,
                    archivedRes = R.string.reports_group_archived_female,
                    onToggle = { id -> id?.let(actions.onToggleCategory) },
                )
                section(
                    titleRes = R.string.reports_grouping_tag,
                    key = "tag",
                    options = options.tags,
                    noNameRes = R.string.reports_group_no_tag,
                    archivedRes = R.string.reports_group_archived_female,
                    onToggle = actions.onToggleTag,
                )
                section(
                    titleRes = R.string.reports_grouping_payment_method,
                    key = "method",
                    options = options.paymentMethods,
                    noNameRes = R.string.reports_group_no_payment_method,
                    archivedRes = R.string.reports_group_archived_male,
                    onToggle = actions.onTogglePaymentMethod,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = actions.onClear,
                    enabled = options.selectedCount > 0,
                    modifier = Modifier.testTag("reports_sheet_clear"),
                ) {
                    Text(stringResource(R.string.reports_filters_clear))
                }
                Button(onClick = actions.onClose, modifier = Modifier.padding(start = 8.dp).testTag("reports_sheet_done")) {
                    Text(stringResource(R.string.reports_filters_done))
                }
            }
        }
    }
}

private fun LazyListScope.section(
    titleRes: Int,
    key: String,
    options: List<FilterOption>,
    noNameRes: Int,
    archivedRes: Int,
    onToggle: (String?) -> Unit,
) {
    item(key = "title-$key") {
        Text(
            text = stringResource(titleRes),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 12.dp).semantics { heading() },
        )
    }
    items(options, key = { "$key-${it.id}" }) { option ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(value = option.isSelected, role = Role.Checkbox, onValueChange = { onToggle(option.id) })
                .testTag("reports_option_${key}_${option.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = option.isSelected, onCheckedChange = null)
            Column(Modifier.padding(start = 12.dp, top = 4.dp, bottom = 4.dp)) {
                Text(option.name ?: stringResource(noNameRes), style = MaterialTheme.typography.bodyLarge)
                val details = listOfNotNull(
                    option.categoryName,
                    stringResource(archivedRes).takeIf { option.isArchived },
                ).joinToString(" · ")
                if (details.isNotEmpty()) {
                    Text(
                        text = details,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
