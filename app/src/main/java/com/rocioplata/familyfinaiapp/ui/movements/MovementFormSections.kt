package com.rocioplata.familyfinaiapp.ui.movements

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.AmountOperator
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import com.rocioplata.familyfinaiapp.domain.movements.DateError
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NoteError
import com.rocioplata.familyfinaiapp.domain.movements.TitleError
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.ui.categories.CategoryIcons
import com.rocioplata.familyfinaiapp.ui.common.rememberMondayFirstDatePickerState
import com.rocioplata.familyfinaiapp.ui.common.rememberUserBlurHandler
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Currency
import java.util.Locale

/** Prefijo de las etiquetas de test de las secciones con una sola familia. */
internal const val MOVEMENT_FORM_TAG = "movement_form"

private const val CATEGORY_COLUMNS = 4

// Con la fuente muy grande, 4 columnas parten los nombres a mitad de palabra: se pasa a 2 (T-23).
private const val LARGE_FONT_SCALE = 1.3f
private const val LARGE_FONT_CATEGORY_COLUMNS = 2

/**
 * Tipo del movimiento. [selected] es nulo con «Transferencia» elegida, que solo se ofrece si hay [onTransferSelect] (021).
 * Con tres opciones, los segmentos cortarían «Transferencia»: se usan chips, que pasan a otra línea si no caben.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TypeSelector(
    selected: MovementType?,
    enabled: Boolean,
    onTypeChange: (MovementType) -> Unit,
    onTransferSelect: (() -> Unit)?,
) {
    val options = listOf(MovementType.EXPENSE, MovementType.INCOME)
    if (onTransferSelect == null) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, option ->
                SegmentedButton(
                    selected = option == selected,
                    onClick = { onTypeChange(option) },
                    enabled = enabled,
                    shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    icon = {
                        SegmentedButtonDefaults.Icon(active = option == selected) {
                            Icon(option.typeIcon(), contentDescription = null, modifier = Modifier.size(SegmentedButtonDefaults.IconSize))
                        }
                    },
                    modifier = Modifier.testTag("movement_form_type_${option.name}"),
                ) {
                    Text(stringResource(option.typeLabelRes()))
                }
            }
        }
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().selectableGroup()) {
        options.forEach { option ->
            TypeChip(option == selected, enabled, option.typeLabelRes(), option.typeIcon(), "movement_form_type_${option.name}") {
                onTypeChange(option)
            }
        }
        TypeChip(
            selected = selected == null,
            enabled = enabled,
            label = R.string.movements_type_transfer,
            icon = Icons.AutoMirrored.Filled.CompareArrows,
            tag = "movement_form_type_TRANSFER",
            onClick = onTransferSelect,
        )
    }
}

@Composable
private fun TypeChip(
    selected: Boolean,
    enabled: Boolean,
    @StringRes label: Int,
    icon: ImageVector,
    tag: String,
    onClick: () -> Unit,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = { Text(stringResource(label)) },
        leadingIcon = {
            Icon(if (selected) Icons.Filled.Check else icon, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
        },
        modifier = Modifier.semantics { role = Role.RadioButton }.testTag(tag),
    )
}

private fun MovementType.typeIcon(): ImageVector =
    if (this == MovementType.EXPENSE) Icons.AutoMirrored.Filled.TrendingDown else Icons.AutoMirrored.Filled.TrendingUp

@StringRes
private fun MovementType.typeLabelRes(): Int =
    if (this == MovementType.EXPENSE) R.string.movements_type_expense else R.string.movements_type_income

/**
 * Monto (RF-05) con sumas y restas (RF-18): los botones "+" y "−" existen porque el teclado numérico no tiene esos
 * signos. Debajo va el error o, si no lo hay, el resultado de la expresión. Al salir del campo el ViewModel la resuelve.
 */
@Composable
internal fun AmountField(
    text: String,
    currency: String?,
    label: String,
    preview: Money?,
    error: AmountError?,
    enabled: Boolean,
    onAmountChange: (String) -> Unit,
    onAmountOperator: (AmountOperator) -> Unit,
    onAmountFocusLost: () -> Unit,
) {
    val decimals = currency?.let { Money.fractionDigitsOf(it) } ?: 0
    val focusRequester = remember { FocusRequester() }
    // Con un `String` el cursor se quedaría donde estaba cuando el ViewModel cambia el texto (un signo añadido, el
    // resultado o el filtro), y lo siguiente se escribiría delante del signo: en ese caso va al final.
    var field by remember { mutableStateOf(TextFieldValue(text, TextRange(text.length))) }
    val value = if (field.text == text) field else TextFieldValue(text, TextRange(text.length))
    OutlinedTextField(
        value = value,
        onValueChange = {
            field = it
            onAmountChange(it.text)
        },
        enabled = enabled,
        label = { Text(label) },
        prefix = currency?.let { code -> { Text(currencySymbol(code)) } },
        trailingIcon = {
            Row {
                AmountOperatorButton(AmountOperator.PLUS, enabled) {
                    onAmountOperator(it)
                    focusRequester.requestFocus()
                }
                AmountOperatorButton(AmountOperator.MINUS, enabled) {
                    onAmountOperator(it)
                    focusRequester.requestFocus()
                }
            }
        },
        textStyle = MaterialTheme.typography.headlineSmall,
        singleLine = true,
        isError = error != null,
        supportingText = when {
            error != null -> { { Text(stringResource(error.messageRes())) } }
            preview != null -> { { Text(stringResource(R.string.movement_form_amount_result, preview.formatted())) } }
            else -> null
        },
        keyboardOptions = KeyboardOptions(keyboardType = if (decimals > 0) KeyboardType.Decimal else KeyboardType.Number),
        modifier = Modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged(rememberUserBlurHandler(onAmountFocusLost))
            .testTag("movement_form_amount"),
    )
}

@Composable
private fun AmountOperatorButton(operator: AmountOperator, enabled: Boolean, onClick: (AmountOperator) -> Unit) {
    val (icon, description) = when (operator) {
        AmountOperator.PLUS -> Icons.Filled.Add to R.string.movement_form_amount_add
        AmountOperator.MINUS -> Icons.Filled.Remove to R.string.movement_form_amount_subtract
    }
    IconButton(
        onClick = { onClick(operator) },
        enabled = enabled,
        modifier = Modifier.testTag("movement_form_amount_${operator.name}"),
    ) {
        Icon(icon, contentDescription = stringResource(description))
    }
}

private fun currencySymbol(code: String): String = Currency.getInstance(code).getSymbol(Locale.getDefault())

private fun AmountError.messageRes() = when (this) {
    AmountError.REQUIRED -> R.string.movement_form_error_amount_required
    AmountError.MUST_BE_POSITIVE -> R.string.movement_form_error_amount_positive
    AmountError.TOO_LARGE -> R.string.movement_form_error_amount_too_large
}

@Composable
internal fun TitleField(title: String, error: TitleError?, enabled: Boolean, onTitleChange: (String) -> Unit) {
    OutlinedTextField(
        value = title,
        onValueChange = onTitleChange,
        enabled = enabled,
        label = { Text(stringResource(R.string.movement_form_title_label)) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let {
            { Text(stringResource(if (it == TitleError.REQUIRED) R.string.movement_form_error_title_required else R.string.movement_form_error_title_too_long)) }
        },
        modifier = Modifier.fillMaxWidth().testTag("movement_form_title"),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CategorySection(
    categories: List<Category>,
    categoryId: String?,
    tags: List<Tag>,
    tagId: String?,
    options: FormOptionsState,
    /** Qué falta y dónde crearlo; nulo si hay categorías que elegir (CA-23). */
    noCategoriesText: String?,
    errorText: String?,
    enabled: Boolean,
    onCategorySelect: (String) -> Unit,
    onTagSelect: (String?) -> Unit,
    onRetryOptions: () -> Unit,
    /** Distingue las secciones cuando la pantalla tiene una por familia (021). */
    tagPrefix: String = MOVEMENT_FORM_TAG,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("${tagPrefix}_categories")) {
        val selectedName = categories.firstOrNull { it.id == categoryId }?.name
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(stringResource(R.string.movement_form_category_label), style = MaterialTheme.typography.titleSmall)
            if (selectedName != null) {
                Text(selectedName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
        }
        when {
            options == FormOptionsState.Loading -> OptionsLoading("${tagPrefix}_options_loading")
            options == FormOptionsState.Error -> OptionsError(onRetryOptions, tagPrefix)
            noCategoriesText != null -> Hint(noCategoriesText, "${tagPrefix}_no_categories")
            else -> {
                val columns = if (LocalDensity.current.fontScale > LARGE_FONT_SCALE) LARGE_FONT_CATEGORY_COLUMNS else CATEGORY_COLUMNS
                FlowRow(
                    maxItemsInEachRow = columns,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                ) {
                    categories.forEach { category ->
                        CategoryTile(
                            category = category,
                            selected = category.id == categoryId,
                            enabled = enabled,
                            onClick = { onCategorySelect(category.id) },
                            tagPrefix = tagPrefix,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    // Completa la última fila para que las casillas tengan siempre el mismo ancho.
                    repeat((columns - categories.size % columns) % columns) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if (errorText != null) FieldError(errorText, "${tagPrefix}_category_error")
        if (tags.isNotEmpty()) {
            Text(stringResource(R.string.movement_form_tags_label), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                tags.forEach { tag ->
                    FilterChip(
                        selected = tag.id == tagId,
                        onClick = { onTagSelect(tag.id) },
                        enabled = enabled,
                        label = {
                            val archived = if (tag.status == TagStatus.DEPRECATED) {
                                " (${stringResource(R.string.movement_detail_archived_female)})"
                            } else {
                                ""
                            }
                            Text("#${tag.name}$archived")
                        },
                        modifier = Modifier.testTag("${tagPrefix}_tag_${tag.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryTile(
    category: Category,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val icon = CategoryIcons.find(category.icon) ?: CategoryIcons.generic
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier
            .heightIn(min = 72.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag("${tagPrefix}_category_${category.id}"),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(icon.icon, contentDescription = null)
            Text(
                text = category.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            // Solo aparece al editar un movimiento cuya categoría se archivó después (RF-10).
            if (category.status == CategoryStatus.DEPRECATED) {
                Text(
                    text = stringResource(R.string.movement_detail_archived_female),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("${tagPrefix}_category_archived_${category.id}"),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PaymentMethodSection(
    paymentMethods: List<PaymentMethod>,
    paymentMethodId: String?,
    options: FormOptionsState,
    /** Qué falta y dónde crearlo; nulo si hay medios que elegir (CA-23). */
    noPaymentMethodsText: String?,
    errorText: String?,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    tagPrefix: String = MOVEMENT_FORM_TAG,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("${tagPrefix}_payment_methods")) {
        Text(stringResource(R.string.movement_form_payment_method_label), style = MaterialTheme.typography.titleSmall)
        when {
            options != FormOptionsState.Ready -> Unit // La sección de categorías ya muestra la carga o el error.
            noPaymentMethodsText != null -> Hint(noPaymentMethodsText, "${tagPrefix}_no_payment_methods")
            else -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().selectableGroup()) {
                paymentMethods.forEach { method ->
                    FilterChip(
                        selected = method.id == paymentMethodId,
                        onClick = { onSelect(method.id) },
                        enabled = enabled,
                        label = {
                            val archived = if (method.status == PaymentMethodStatus.DEPRECATED) {
                                " (${stringResource(R.string.movement_detail_archived_male)})"
                            } else {
                                ""
                            }
                            Text("${method.name}$archived")
                        },
                        leadingIcon = { Icon(Icons.Filled.CreditCard, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        modifier = Modifier.testTag("${tagPrefix}_payment_${method.id}"),
                    )
                }
            }
        }
        if (errorText != null) FieldError(errorText, "${tagPrefix}_payment_error")
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun DateSection(
    date: LocalDate,
    today: LocalDate,
    error: DateError?,
    enabled: Boolean,
    onToday: () -> Unit,
    onYesterday: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val yesterday = today.minusDays(1)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("movement_form_date_section")) {
        Text(stringResource(R.string.movement_form_date_label), style = MaterialTheme.typography.titleSmall)
        Text(formatDate(date), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.testTag("movement_form_date"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = date == today,
                onClick = onToday,
                enabled = enabled,
                label = { Text(stringResource(R.string.movement_form_date_today)) },
                modifier = Modifier.testTag("movement_form_date_today"),
            )
            FilterChip(
                selected = date == yesterday,
                onClick = onYesterday,
                enabled = enabled,
                label = { Text(stringResource(R.string.movement_form_date_yesterday)) },
                modifier = Modifier.testTag("movement_form_date_yesterday"),
            )
            FilterChip(
                selected = date != today && date != yesterday,
                onClick = { picking = true },
                enabled = enabled,
                label = { Text(stringResource(R.string.movement_form_date_other)) },
                modifier = Modifier.testTag("movement_form_date_other"),
            )
        }
        if (error == DateError.FUTURE) {
            FieldError(stringResource(R.string.movement_form_error_date_future), "movement_form_date_error")
        }
    }
    if (picking) {
        val pickerState = rememberMondayFirstDatePickerState(
            initialSelectedDateMillis = date.toUtcMillis(),
            selectableDates = NotAfter(today),
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { onDateSelect(it.toUtcDate()) }
                        picking = false
                    },
                    modifier = Modifier.testTag("movement_form_date_confirm"),
                ) { Text(stringResource(R.string.movement_form_date_accept)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(R.string.movement_form_date_cancel)) }
            },
        ) {
            DatePicker(state = pickerState, modifier = Modifier.testTag("movement_form_date_picker"))
        }
    }
}

/** El selector de fecha de Material trabaja con la medianoche UTC del día elegido. */
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
internal class NotAfter(private val today: LocalDate) : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long): Boolean = !utcTimeMillis.toUtcDate().isAfter(today)
    override fun isSelectableYear(year: Int): Boolean = year <= today.year
}

@Composable
internal fun NoteField(note: String, error: NoteError?, enabled: Boolean, onNoteChange: (String) -> Unit) {
    OutlinedTextField(
        value = note,
        onValueChange = onNoteChange,
        enabled = enabled,
        label = { Text(stringResource(R.string.movement_form_note_label)) },
        minLines = 3,
        isError = error != null,
        supportingText = error?.let {
            { if (it == NoteError.TOO_LONG) Text(stringResource(R.string.movement_form_error_note_too_long)) }
        },
        modifier = Modifier.fillMaxWidth().testTag("movement_form_note"),
    )
}

@Composable
internal fun SaveButton(text: String, isSaving: Boolean, enabled: Boolean, onSave: () -> Unit) {
    Button(
        onClick = onSave,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("movement_form_save"),
    ) {
        if (isSaving) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp).testTag("movement_form_saving"), strokeWidth = 2.dp)
        } else {
            Icon(Icons.Filled.Check, contentDescription = null)
        }
        Text(
            text = text,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
internal fun DiscardDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("movement_form_discard_dialog"),
        title = { Text(stringResource(R.string.movement_form_discard_title)) },
        text = { Text(stringResource(R.string.movement_form_discard_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("movement_form_discard_confirm")) {
                Text(stringResource(R.string.movement_form_discard_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("movement_form_discard_keep")) {
                Text(stringResource(R.string.movement_form_discard_keep_editing))
            }
        },
    )
}

@Composable
private fun OptionsLoading(tag: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(stringResource(R.string.movement_form_options_loading), modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun OptionsError(onRetry: () -> Unit, tagPrefix: String) {
    Column(modifier = Modifier.testTag("${tagPrefix}_options_error")) {
        Text(
            text = stringResource(R.string.movement_form_options_error),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onRetry, modifier = Modifier.testTag("${tagPrefix}_options_retry")) {
            Text(stringResource(R.string.movements_retry))
        }
    }
}

/** Explica qué falta y dónde crearlo (CA-23). */
@Composable
internal fun Hint(text: String, tag: String, announce: Boolean = false) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) { if (announce) liveRegion = LiveRegionMode.Polite }
            .testTag(tag),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(12.dp))
    }
}

@Composable
internal fun FieldError(text: String, tag: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag(tag),
    )
}
