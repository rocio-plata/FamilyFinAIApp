package com.rocioplata.familyfinaiapp.ui.movements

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.ui.common.ReceiptPhotoDialog
import com.rocioplata.familyfinaiapp.ui.common.ReceiptThumbnail
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.AmountOperator
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.LocalDate

/**
 * Formulario "Nuevo movimiento" a pantalla completa (RF-05 a RF-07, RF-16): "X", familia y moneda, tipo, monto,
 * concepto, cuadrícula de categorías con sus etiquetas, medio de pago, fecha con accesos rápidos y selector sin
 * días futuros, observaciones y "Guardar movimiento". Sin estado: recibe [state] y callbacks; la "X" y atrás
 * pasan por [onClose], que decide si pide confirmar el descarte (CA-19).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovementFormContent(
    state: MovementFormUiState,
    familyName: String,
    onClose: () -> Unit,
    onTypeChange: (MovementType) -> Unit,
    onAmountChange: (String) -> Unit,
    onAmountOperator: (AmountOperator) -> Unit,
    onAmountFocusLost: () -> Unit,
    onTitleChange: (String) -> Unit,
    onCategorySelect: (String) -> Unit,
    onTagSelect: (String?) -> Unit,
    onPaymentMethodSelect: (String) -> Unit,
    onToday: () -> Unit,
    onYesterday: () -> Unit,
    onDateSelect: (LocalDate) -> Unit,
    onNoteChange: (String) -> Unit,
    onSave: () -> Unit,
    onRetryOptions: () -> Unit,
    onConfirmDiscard: () -> Unit,
    onDismissDiscard: () -> Unit,
    onNoticeConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    /** Solo al revisar una sugerencia de IA: «Descartar sugerencia» (la confirmación la pide quien la recibe). */
    onDiscardSuggestion: (() -> Unit)? = null,
    /** «Transferencia» en el selector de tipo (021); solo se ofrece si [MovementFormUiState.offersTransfer]. */
    onTransferSelect: (() -> Unit)? = null,
) {
    // Siempre activo: mientras se guarda, el ViewModel ignora el cierre y atrás no debe llegar a la pantalla de abajo.
    BackHandler(onBack = onClose)

    val snackbar = remember { SnackbarHostState() }
    val notice = state.notice
    val noticeText = notice?.let { stringResource(it.messageRes()) }
    var message by remember { mutableStateOf<String?>(null) }
    // Consumir el aviso cambia la clave del primer efecto: el aviso se muestra aparte para no cancelarse a sí mismo.
    LaunchedEffect(notice) {
        if (notice != null) {
            onNoticeConsumed()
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
        modifier = modifier.testTag("movement_form_screen"),
        snackbarHost = { SnackbarHost(snackbar, modifier = Modifier.imePadding()) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            when {
                                state.isEditing -> R.string.movement_edit_title
                                state.suggestion != null -> R.string.ai_review_title
                                else -> R.string.movement_create_title
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onClose, enabled = !state.isSaving, modifier = Modifier.testTag("movement_form_close")) {
                        Icon(Icons.Filled.Close, stringResource(R.string.movement_form_close_description))
                    }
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
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("movement_form_content"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            FamilyLine(familyName, state.currency)
            state.suggestion?.let { SuggestionHeader(it) }
            if (state.isLoadingMovement) {
                LoadingMovement()
            } else {
                if (state.savedPartially) {
                    Hint(stringResource(R.string.movement_form_partial_saved), "movement_form_partial")
                }
                // El tipo de un movimiento no se puede cambiar al editarlo (RF-09).
                TypeSelector(
                    selected = state.type,
                    enabled = !state.isSaving && !state.isEditing,
                    onTypeChange = onTypeChange,
                    onTransferSelect = onTransferSelect?.takeIf { state.offersTransfer },
                )
                val isExpense = state.type == MovementType.EXPENSE
                val enabled = !state.isSaving
                AmountField(
                    text = state.amountText,
                    currency = state.currency,
                    label = stringResource(if (isExpense) R.string.movement_form_amount_expense else R.string.movement_form_amount_income),
                    preview = state.amountPreview,
                    error = state.errors.amount,
                    enabled = enabled && !state.currencyMissing,
                    onAmountChange = onAmountChange,
                    onAmountOperator = onAmountOperator,
                    onAmountFocusLost = onAmountFocusLost,
                )
                TitleField(state.title, state.errors.title, enabled, onTitleChange)
                CategorySection(
                    categories = state.categories,
                    categoryId = state.categoryId,
                    tags = state.tags,
                    tagId = state.tagId,
                    options = state.options,
                    noCategoriesText = if (state.noCategories) {
                        stringResource(
                            if (isExpense) R.string.movement_form_no_expense_categories else R.string.movement_form_no_income_categories,
                        )
                    } else {
                        null
                    },
                    errorText = if (state.errors.category) stringResource(R.string.movement_form_error_category_required) else null,
                    enabled = enabled,
                    onCategorySelect = onCategorySelect,
                    onTagSelect = onTagSelect,
                    onRetryOptions = onRetryOptions,
                )
                PaymentMethodSection(
                    paymentMethods = state.paymentMethods,
                    paymentMethodId = state.paymentMethodId,
                    options = state.options,
                    noPaymentMethodsText = if (state.noPaymentMethods) stringResource(R.string.movement_form_no_payment_methods) else null,
                    errorText = if (state.errors.paymentMethod) {
                        stringResource(R.string.movement_form_error_payment_method_required)
                    } else {
                        null
                    },
                    enabled = enabled,
                    onSelect = onPaymentMethodSelect,
                )
                DateSection(state.date, state.today, state.errors.date, enabled, onToday, onYesterday, onDateSelect)
                NoteField(state.note, state.errors.note, enabled, onNoteChange)
                if (state.currencyMissing) {
                    Hint(stringResource(R.string.movement_form_currency_missing), "movement_form_currency_missing")
                }
                SaveButton(
                    text = stringResource(
                        when {
                            state.isEditing -> R.string.movement_form_save_changes
                            state.suggestion != null -> R.string.ai_review_confirm
                            else -> R.string.movement_form_save
                        },
                    ),
                    isSaving = state.isSaving,
                    enabled = enabled && !state.currencyMissing,
                    onSave = onSave,
                )
                if (state.suggestion != null && onDiscardSuggestion != null) {
                    TextButton(
                        onClick = onDiscardSuggestion,
                        enabled = !state.isSaving,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("ai_review_discard"),
                    ) { Text(stringResource(R.string.ai_review_discard)) }
                }
            }
        }
    }
    if (state.confirmingDiscard) DiscardDialog(onConfirmDiscard, onDismissDiscard)
}

@Composable
private fun FamilyLine(familyName: String, currency: String?) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("movement_form_family"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = familyName,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(end = 8.dp),
        )
        Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(
                text = currency ?: stringResource(R.string.movement_form_currency_unknown),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag("movement_form_currency"),
            )
        }
    }
}

/**
 * Badge «Sugerido por IA», el texto que escribió la persona o el recibo (017) y los avisos de la revisión (RF-04, RF-06,
 * CA-19). Todo es texto que lee TalkBack, no solo color o icono, y los avisos se anuncian al aparecer (CA-17).
 */
@Composable
internal fun SuggestionHeader(review: SuggestionReview) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("ai_review_header")) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.semantics(mergeDescendants = true) {}.testTag("ai_review_badge"),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                    text = stringResource(R.string.ai_review_badge),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
        when (val reference = review.reference) {
            is ReviewReference.Text -> ReferenceText(
                label = stringResource(R.string.ai_review_raw_text_label),
                text = reference.rawText,
                tag = "ai_review_raw_text",
            )
            is ReviewReference.Receipt -> ReceiptReference(reference)
        }
        if (review.lowConfidence) {
            Hint(stringResource(R.string.ai_review_low_confidence), "ai_review_low_confidence", announce = true)
        }
        if (review.otherCurrency) {
            Hint(stringResource(R.string.ai_review_other_currency), "ai_review_other_currency", announce = true)
        }
    }
}

/** El comercio y, si la foto sigue en memoria, su miniatura ampliable (RF-05 de la 017); desde la lista, solo el comercio. */
@Composable
private fun ReceiptReference(reference: ReviewReference.Receipt) {
    var enlarged by rememberSaveable { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        reference.image?.let { image ->
            ReceiptThumbnail(
                image = image,
                onClick = { enlarged = true },
                modifier = Modifier.testTag("ai_review_receipt_thumbnail"),
            )
        }
        ReferenceText(
            label = stringResource(R.string.ai_review_receipt_label),
            text = reference.merchantName,
            tag = "ai_review_receipt",
            modifier = Modifier.weight(1f),
        )
    }
    val image = reference.image
    if (enlarged && image != null) ReceiptPhotoDialog(image, onDismiss = { enlarged = false })
}

@Composable
private fun ReferenceText(label: String, text: String, tag: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag(tag)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LoadingMovement() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp).testTag("movement_form_loading"),
        contentAlignment = Alignment.Center,
    ) { CircularProgressIndicator() }
}

private val previewCategories = listOf(
    Category("c1", CategoryType.EXPENSE, "Comestibles", "shopping_cart", CategoryStatus.ACTIVE, listOf(Tag("t1", "supermercado", TagStatus.ACTIVE, 0))),
    Category("c2", CategoryType.EXPENSE, "Servicios", "bolt", CategoryStatus.ACTIVE, emptyList()),
    Category("c3", CategoryType.EXPENSE, "Restaurantes", "restaurant", CategoryStatus.ACTIVE, emptyList()),
)

@Preview(showBackground = true, showSystemUi = true)
@Composable
private fun MovementFormContentPreview() {
    FamilyFinAIAppTheme {
        MovementFormContent(
            state = MovementFormUiState(
                type = MovementType.EXPENSE, amountText = "45900", currency = "CLP", title = "Supermercado Jumbo",
                categories = previewCategories, categoryId = "c1", tags = previewCategories[0].tags, tagId = "t1",
                paymentMethods = listOf(PaymentMethod("m1", "Tarjeta", PaymentMethodStatus.ACTIVE)), paymentMethodId = "m1",
                date = LocalDate.of(2026, 11, 16), today = LocalDate.of(2026, 11, 16), note = "",
                errors = MovementFormErrors(), options = FormOptionsState.Ready, noCategories = false,
                noPaymentMethods = false, isSaving = false, confirmingDiscard = false, notice = null,
            ),
            familyName = "Familia Plata",
            onClose = {}, onTypeChange = {}, onAmountChange = {}, onAmountOperator = {}, onAmountFocusLost = {},
            onTitleChange = {}, onCategorySelect = {},
            onTagSelect = {}, onPaymentMethodSelect = {}, onToday = {}, onYesterday = {}, onDateSelect = {},
            onNoteChange = {}, onSave = {}, onRetryOptions = {}, onConfirmDiscard = {}, onDismissDiscard = {},
            onNoticeConsumed = {},
        )
    }
}
