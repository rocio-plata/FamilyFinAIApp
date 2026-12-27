package com.rocioplata.familyfinaiapp.ui.transfers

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.ai.TransferIssue
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.AmountOperator
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.ui.movements.AmountField
import com.rocioplata.familyfinaiapp.ui.movements.CategorySection
import com.rocioplata.familyfinaiapp.ui.movements.DateSection
import com.rocioplata.familyfinaiapp.ui.movements.DiscardDialog
import com.rocioplata.familyfinaiapp.ui.movements.FieldError
import com.rocioplata.familyfinaiapp.ui.movements.FormOptionsState
import com.rocioplata.familyfinaiapp.ui.movements.Hint
import com.rocioplata.familyfinaiapp.ui.movements.NoteField
import com.rocioplata.familyfinaiapp.ui.movements.PaymentMethodSection
import com.rocioplata.familyfinaiapp.ui.movements.SaveButton
import com.rocioplata.familyfinaiapp.ui.movements.SuggestionHeader
import com.rocioplata.familyfinaiapp.ui.movements.TitleField
import com.rocioplata.familyfinaiapp.ui.movements.TypeSelector
import com.rocioplata.familyfinaiapp.ui.movements.messageRes
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.LocalDate

/** Lo que la persona puede hacer en el formulario; por defecto nada, para previsualizaciones y tests. */
data class TransferFormActions(
    val onClose: () -> Unit = {},
    val onTypeSelect: (MovementType) -> Unit = {},
    val onInvert: () -> Unit = {},
    val onCounterpartSelect: (String) -> Unit = {},
    val onAmountChange: (String) -> Unit = {},
    val onAmountOperator: (AmountOperator) -> Unit = {},
    val onAmountFocusLost: () -> Unit = {},
    val onTitleChange: (String) -> Unit = {},
    val onCategorySelect: (TransferSide, String) -> Unit = { _, _ -> },
    val onTagSelect: (TransferSide, String?) -> Unit = { _, _ -> },
    val onPaymentMethodSelect: (TransferSide, String) -> Unit = { _, _ -> },
    val onRetryOptions: (TransferSide) -> Unit = {},
    val onRetryLoad: () -> Unit = {},
    val onToday: () -> Unit = {},
    val onYesterday: () -> Unit = {},
    val onDateSelect: (LocalDate) -> Unit = {},
    val onNoteChange: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onConfirmDiscard: () -> Unit = {},
    val onDismissDiscard: () -> Unit = {},
    val onNoticeConsumed: () -> Unit = {},
    /** Solo al revisar una sugerencia de IA: «Descartar sugerencia» (la confirmación la pide quien la recibe). */
    val onDiscardSuggestion: (() -> Unit)? = null,
)

/**
 * «Nuevo movimiento» con «Transferencia» elegida (RF-02 a RF-04 de la 021): origen y destino, la otra familia, los datos
 * comunes y un bloque por familia, siempre primero el origen. Sin estado; comparte las secciones del formulario normal.
 * Al editar (RF-09) las familias se ven pero no se cambian, y antes se lee la transferencia.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferFormContent(state: TransferFormUiState, actions: TransferFormActions, modifier: Modifier = Modifier) {
    BackHandler(onBack = actions.onClose)

    val snackbar = remember { SnackbarHostState() }
    val notice = state.notice
    val noticeText = notice?.let { transferFailureText(it.failure, state.own.familyName, it.counterpartName) }
    var message by remember { mutableStateOf<String?>(null) }
    // Como en el formulario normal: consumir el aviso cambia la clave del efecto, así que se muestra aparte.
    LaunchedEffect(notice) {
        if (notice != null) {
            actions.onNoticeConsumed()
            message = noticeText
        }
    }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            message = null
        }
    }

    Scaffold(
        modifier = modifier.testTag("transfer_form_screen"),
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.imePadding()) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when {
                                state.isEditing -> R.string.transfer_form_edit_title
                                state.suggestion != null -> R.string.ai_review_title
                                else -> R.string.movement_create_title
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = actions.onClose, enabled = !state.isSaving, modifier = Modifier.testTag("movement_form_close")) {
                        Icon(Icons.Filled.Close, stringResource(R.string.movement_form_close_description))
                    }
                },
            )
        },
    ) { innerPadding ->
        val enabled = !state.isSaving
        when (val load = state.load) {
            TransferLoad.Ready -> Unit
            TransferLoad.Loading -> {
                LoadingTransfer(Modifier.padding(innerPadding))
                return@Scaffold
            }
            is TransferLoad.Failed -> {
                TransferUnavailable(load, state.own.familyName, state.isEditing, actions, Modifier.padding(innerPadding))
                return@Scaffold
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("transfer_form_content"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            state.suggestion?.let { SuggestionHeader(it) }
            if (state.isEditing) {
                DirectionCard(state, enabled, onInvert = null)
                Text(
                    text = stringResource(R.string.transfer_form_edit_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("transfer_form_edit_hint"),
                )
            } else {
                TypeSelector(selected = null, enabled = enabled, onTypeChange = actions.onTypeSelect, onTransferSelect = {})
                DirectionCard(state, enabled, actions.onInvert)
                CounterpartSelector(state, enabled, actions.onCounterpartSelect)
            }
            AmountField(
                text = state.amountText,
                currency = state.currency,
                label = stringResource(R.string.transfer_form_amount),
                preview = state.amountPreview,
                error = state.errors.amount,
                enabled = enabled && !state.currencyMissing,
                onAmountChange = actions.onAmountChange,
                onAmountOperator = actions.onAmountOperator,
                onAmountFocusLost = actions.onAmountFocusLost,
            )
            TitleField(state.title, state.errors.title, enabled, actions.onTitleChange)
            val ownIsOrigin = state.direction == TransferDirection.OUT
            state.origin?.let {
                SideBlock(it, if (ownIsOrigin) TransferSide.OWN else TransferSide.COUNTERPART, isOrigin = true, enabled, actions)
            }
            state.destination?.let {
                SideBlock(it, if (ownIsOrigin) TransferSide.COUNTERPART else TransferSide.OWN, isOrigin = false, enabled, actions)
            }
            HorizontalDivider()
            DateSection(
                state.date, state.today, state.errors.date, enabled, actions.onToday, actions.onYesterday, actions.onDateSelect,
            )
            NoteField(state.note, state.errors.note, enabled, actions.onNoteChange)
            state.counterpart?.let {
                Hint(stringResource(R.string.transfer_form_privacy, state.own.familyName, it.familyName), "transfer_form_privacy")
            }
            if (state.currencyMissing) {
                Hint(stringResource(R.string.movement_form_currency_missing), "movement_form_currency_missing")
            }
            SaveButton(
                stringResource(
                    when {
                        state.isEditing -> R.string.movement_form_save_changes
                        state.suggestion != null -> R.string.ai_review_confirm
                        else -> R.string.transfer_form_save
                    },
                ),
                state.isSaving, state.canSave, actions.onSave,
            )
            if (state.suggestion != null && actions.onDiscardSuggestion != null) {
                TextButton(
                    onClick = actions.onDiscardSuggestion,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_review_discard"),
                ) { Text(stringResource(R.string.ai_review_discard)) }
            }
        }
    }
    if (state.confirmingDiscard) DiscardDialog(actions.onConfirmDiscard, actions.onDismissDiscard)
}

@Composable
private fun LoadingTransfer(modifier: Modifier) {
    Box(modifier.fillMaxSize().testTag("transfer_form_loading"), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

/** La transferencia no se pudo leer o ya no se puede editar: el motivo y, si sirve, reintentar. */
@Composable
private fun TransferUnavailable(
    load: TransferLoad.Failed,
    ownName: String,
    isEditing: Boolean,
    actions: TransferFormActions,
    modifier: Modifier,
) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp).testTag("transfer_form_unavailable"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = transferFailureText(load.failure, ownName, counterpartName = null),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
        if (load.canRetry) {
            Button(onClick = actions.onRetryLoad, modifier = Modifier.testTag("transfer_form_load_retry")) {
                Text(stringResource(R.string.header_retry))
            }
        }
        TextButton(onClick = actions.onClose, modifier = Modifier.testTag("transfer_form_load_back")) {
            Text(stringResource(if (isEditing) R.string.transfer_form_load_back else R.string.transfer_form_load_back_to_proposals))
        }
    }
}

/** «Sale de … / Entra en …» con el botón de invertir (RF-02); sin [onInvert], solo las muestra. */
@Composable
private fun DirectionCard(state: TransferFormUiState, enabled: Boolean, onInvert: (() -> Unit)?) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                DirectionLine(stringResource(R.string.transfer_form_from), state.origin?.familyName, "transfer_form_from")
                DirectionLine(stringResource(R.string.transfer_form_to), state.destination?.familyName, "transfer_form_to")
            }
            if (onInvert != null) {
                IconButton(onClick = onInvert, enabled = enabled, modifier = Modifier.testTag("transfer_form_invert")) {
                    Icon(Icons.Filled.SwapVert, stringResource(R.string.transfer_form_invert))
                }
            }
        }
    }
}

@Composable
private fun DirectionLine(label: String, familyName: String?, tag: String) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}.testTag(tag)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(familyName ?: stringResource(R.string.transfer_form_not_chosen), style = MaterialTheme.typography.titleMedium)
    }
}

/** Las demás familias; las que no se pueden elegir se leen con su motivo. */
@Composable
private fun CounterpartSelector(state: TransferFormUiState, enabled: Boolean, onSelect: (String) -> Unit) {
    val title = if (state.direction == TransferDirection.OUT) {
        R.string.transfer_form_choose_destination
    } else {
        R.string.transfer_form_choose_origin
    }
    Column(modifier = Modifier.testTag("transfer_form_families")) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        state.issue?.let {
            Hint(
                when (it) {
                    TransferIssue.AMBIGUOUS_FAMILY -> stringResource(R.string.transfer_form_issue_ambiguous)
                    TransferIssue.OTHER_CURRENCY -> stringResource(R.string.transfer_form_issue_currency, state.own.familyName)
                },
                "transfer_form_issue",
                announce = true,
            )
        }
        Column(modifier = Modifier.selectableGroup()) {
            state.families.forEach { family ->
                FamilyRow(family, family.id == state.counterpartId, enabled && family.isEligible, state.currencyMissing) {
                    onSelect(family.id)
                }
            }
        }
        if (state.families.isEmpty()) {
            Hint(stringResource(R.string.transfer_form_no_other_families), "transfer_form_no_families", announce = true)
        } else if (state.noEligibleFamilies && !state.currencyMissing) {
            Hint(stringResource(R.string.transfer_form_no_eligible_families, state.own.familyName), "transfer_form_no_families")
        }
        if (state.errors.counterpart) {
            FieldError(stringResource(R.string.transfer_form_error_counterpart), "transfer_form_counterpart_error")
        }
    }
}

@Composable
private fun FamilyRow(
    family: CounterpartOption,
    selected: Boolean,
    enabled: Boolean,
    /** Sin la moneda de la familia activa no se puede decir que la de esta sea otra. */
    ownCurrencyMissing: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag("transfer_form_family_${family.id}"),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled, modifier = Modifier.padding(horizontal = 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = family.name,
                style = MaterialTheme.typography.bodyLarge,
                color = if (family.isEligible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!family.isEligible && !ownCurrencyMissing) {
                Text(
                    text = family.currency?.let { stringResource(R.string.transfer_form_other_currency, it) }
                        ?: stringResource(R.string.transfer_form_unknown_currency),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Categoría, etiqueta y medio de una familia, con su nombre en el encabezado y en los avisos (CA-04, CA-20). */
@Composable
private fun SideBlock(
    side: TransferSideUiState,
    which: TransferSide,
    isOrigin: Boolean,
    enabled: Boolean,
    actions: TransferFormActions,
) {
    val name = side.familyName
    val tagPrefix = sideTag(which)
    // Sin caja: un margen interior estrecharía las casillas y partiría los nombres de las categorías.
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.semantics { isTraversalGroup = true }.testTag(tagPrefix),
    ) {
        HorizontalDivider()
        Text(
            text = stringResource(if (isOrigin) R.string.transfer_form_origin_title else R.string.transfer_form_destination_title, name),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() }.testTag("${tagPrefix}_title"),
        )
        side.failure?.let { FieldError(stringResource(it.messageRes()), "${tagPrefix}_failure") }
        CategorySection(
            categories = side.categories,
            categoryId = side.categoryId,
            tags = side.tags,
            tagId = side.tagId,
            options = side.options,
            noCategoriesText = if (side.noCategories) {
                stringResource(
                    if (isOrigin) R.string.transfer_form_no_expense_categories else R.string.transfer_form_no_income_categories,
                    name,
                )
            } else {
                null
            },
            errorText = if (side.categoryError) stringResource(R.string.transfer_form_error_category, name) else null,
            enabled = enabled,
            onCategorySelect = { actions.onCategorySelect(which, it) },
            onTagSelect = { actions.onTagSelect(which, it) },
            onRetryOptions = { actions.onRetryOptions(which) },
            tagPrefix = tagPrefix,
        )
        PaymentMethodSection(
            paymentMethods = side.paymentMethods,
            paymentMethodId = side.paymentMethodId,
            options = side.options,
            noPaymentMethodsText = if (side.noPaymentMethods) stringResource(R.string.transfer_form_no_payment_methods, name) else null,
            errorText = if (side.paymentMethodError) stringResource(R.string.transfer_form_error_payment_method, name) else null,
            enabled = enabled,
            onSelect = { actions.onPaymentMethodSelect(which, it) },
            tagPrefix = tagPrefix,
        )
    }
}

private fun sideTag(side: TransferSide) = if (side == TransferSide.OWN) "transfer_own" else "transfer_counterpart"

private fun previewSide(name: String, type: CategoryType) = TransferSideUiState(
    familyName = name,
    categories = listOf(Category("c-$name", type, "Hogar", "home", CategoryStatus.ACTIVE, emptyList())),
    categoryId = "c-$name",
    tags = emptyList(),
    tagId = null,
    paymentMethods = listOf(PaymentMethod("m-$name", "Transferencia", PaymentMethodStatus.ACTIVE)),
    paymentMethodId = "m-$name",
    options = FormOptionsState.Ready,
    noCategories = false,
    noPaymentMethods = false,
)

@Preview(showBackground = true, heightDp = 1600)
@Composable
private fun TransferFormContentPreview() {
    FamilyFinAIAppTheme {
        TransferFormContent(
            state = TransferFormUiState(
                direction = TransferDirection.OUT,
                families = listOf(
                    CounterpartOption("f-2", "Casa", "CLP", isEligible = true),
                    CounterpartOption("f-3", "Viaje", "USD", isEligible = false),
                ),
                counterpartId = "f-2",
                amountText = "50000",
                amountPreview = null,
                currency = "CLP",
                title = "Arriendo",
                note = "",
                date = LocalDate.of(2026, 11, 16),
                today = LocalDate.of(2026, 11, 16),
                own = previewSide("Personal", CategoryType.EXPENSE),
                counterpart = previewSide("Casa", CategoryType.INCOME),
                errors = TransferFormErrors(),
                isSaving = false,
                confirmingDiscard = false,
                notice = null,
            ),
            actions = TransferFormActions(),
        )
    }
}
