package com.rocioplata.familyfinaiapp.ui.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R

/**
 * Medio de pago predeterminado del propio usuario, dentro de su fila de «Mi familia» (RF-26 a RF-29). Con opciones es un
 * campo de solo lectura con menú: elegir otro llama a [onSelect] sin confirmación; si no, se explica el motivo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DefaultPaymentMethodField(
    section: DefaultPaymentMethodSection,
    enabled: Boolean,
    onSelect: (paymentMethodId: String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.family_default_payment_label)
    Column(
        modifier = modifier.fillMaxWidth().testTag("default_payment_section"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        when (section) {
            DefaultPaymentMethodSection.Loading -> {
                Label(label)
                val description = stringResource(R.string.family_default_payment_loading)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp).semantics { contentDescription = description }.testTag("default_payment_loading"),
                        strokeWidth = 2.dp,
                    )
                    Text(description, style = MaterialTheme.typography.bodyMedium)
                }
            }
            DefaultPaymentMethodSection.RequiresConnection -> {
                Label(label)
                Text(
                    text = stringResource(R.string.family_default_payment_requires_connection),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("default_payment_offline"),
                )
            }
            is DefaultPaymentMethodSection.Error -> {
                Label(label)
                Text(
                    text = stringResource(R.string.family_default_payment_error),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("default_payment_error"),
                )
                TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp).testTag("default_payment_retry")) {
                    Text(stringResource(R.string.family_default_payment_retry))
                }
            }
            is DefaultPaymentMethodSection.Content -> {
                val current = when {
                    section.currentName != null -> section.currentName
                    section.isUnavailable -> stringResource(R.string.family_default_payment_unavailable)
                    else -> stringResource(R.string.family_default_payment_none)
                }
                if (section.canChoose) {
                    DefaultPaymentMethodMenu(section, current, label, enabled, onSelect)
                } else {
                    Label(label)
                    Text(current, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("default_payment_current"))
                    Text(
                        text = stringResource(R.string.family_default_payment_no_options),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("default_payment_no_options"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DefaultPaymentMethodMenu(
    section: DefaultPaymentMethodSection.Content,
    current: String,
    label: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val usable = enabled && !section.isSaving
    val savingDescription = stringResource(R.string.family_default_payment_saving)
    // La etiqueta va encima y no flotando en el borde: con texto grande ocupa varias líneas y se montaría sobre lo de arriba.
    Label(label)
    ExposedDropdownMenuBox(expanded = expanded && usable, onExpandedChange = { if (usable) expanded = it }) {
        OutlinedTextField(
            value = current,
            onValueChange = {},
            readOnly = true,
            enabled = usable,
            maxLines = 2,
            trailingIcon = {
                if (section.isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp).semantics { contentDescription = savingDescription }
                            .testTag("default_payment_saving"),
                        strokeWidth = 2.dp,
                    )
                } else {
                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && usable)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = usable)
                .semantics { contentDescription = label }
                .testTag("default_payment_field"),
        )
        ExposedDropdownMenu(expanded = expanded && usable, onDismissRequest = { expanded = false }) {
            section.options.forEach { option ->
                val isCurrent = option.id == section.currentId
                DropdownMenuItem(
                    text = { Text(option.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        expanded = false
                        onSelect(option.id)
                    },
                    // El actual se marca con un icono y se anuncia como seleccionado, no solo con color.
                    leadingIcon = {
                        if (isCurrent) Icon(Icons.Filled.Check, contentDescription = null) else Spacer(Modifier.size(24.dp))
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .semantics { selected = isCurrent }
                        .testTag("default_payment_option_${option.id}"),
                )
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
