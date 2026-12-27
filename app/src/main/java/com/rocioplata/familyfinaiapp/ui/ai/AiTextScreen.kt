package com.rocioplata.familyfinaiapp.ui.ai

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.rocioplata.familyfinaiapp.FamilyFinApp
import com.rocioplata.familyfinaiapp.ui.movements.MovementFormScreen
import com.rocioplata.familyfinaiapp.ui.movements.TransferAccess

/**
 * Entrada con estado de «Escribir con IA» (RF-02, RF-03) y de la revisión de una sugerencia encima. [viewModelKey] lleva
 * la sesión, la familia y la apertura de la ruta (`main-<generación>-ai-text-<familia>-<apertura>`): cada apertura empieza
 * con el campo vacío y el estado sobrevive a recrear la pantalla. Con [initialSuggestionId] empieza en la revisión de esa
 * sugerencia (tocada en la lista de la pestaña «IA»). La disponibilidad de «Dictar» y de la cámara se vuelve a consultar en
 * `ON_START`.
 */
@Composable
fun AiTextScreen(
    familyId: String,
    familyName: String,
    currency: String?,
    viewModelKey: String,
    onExit: (AiTextExit) -> Unit,
    onInsufficientRole: () -> Unit,
    onCurrencyMismatch: () -> Unit,
    modifier: Modifier = Modifier,
    initialSuggestionId: String? = null,
    /** Las demás familias y qué pasa al registrar una transferencia (021). */
    transferAccess: TransferAccess? = null,
) {
    val hasOtherFamilies = transferAccess?.otherFamilies?.isNotEmpty() == true
    val context = LocalContext.current
    val container = (context.applicationContext as FamilyFinApp).container
    val viewModel: AiTextViewModel = viewModel(
        key = viewModelKey,
        factory = viewModelFactory {
            initializer {
                AiTextViewModel(
                    repository = container.aiSuggestionsRepository,
                    familyId = familyId,
                    familyCurrency = currency,
                    dates = container.movementDates,
                    connectivity = container.connectivityObserver,
                    onExit = onExit,
                    onInsufficientRole = onInsufficientRole,
                    initialSuggestionId = initialSuggestionId,
                    receiptPreparer = container.receiptImagePreparer,
                    receiptFiles = container.receiptFiles,
                    hasOtherFamilies = hasOtherFamilies,
                )
            }
        },
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(hasOtherFamilies) { viewModel.onOtherFamiliesChange(hasOtherFamilies) }
    // Capacidad del dispositivo, no estado de la pantalla: se vuelve a consultar al volver a primer plano (RF-02).
    var dictationAvailable by remember { mutableStateOf(isSpeechRecognitionAvailable(context)) }
    var cameraAvailable by remember { mutableStateOf(isCameraAvailable(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        viewModel.onStart()
        dictationAvailable = isSpeechRecognitionAvailable(context)
        cameraAvailable = isCameraAvailable(context)
    }
    val dictate = rememberDictateAction(
        onResult = viewModel::onDictationResult,
        onUnavailable = { dictationAvailable = isSpeechRecognitionAvailable(context) },
    )
    // El URI de la cámara queda en el ViewModel antes de abrirla: el resultado llega aunque se recree la actividad (CA-13).
    val receiptPickers = rememberReceiptPickers(
        newCaptureUri = container.receiptFiles::newCaptureUri,
        onCaptureRequested = viewModel::onCaptureRequested,
        onCaptureResult = viewModel::onCaptureResult,
        onPicked = viewModel::onReceiptPicked,
        onCameraUnavailable = { cameraAvailable = isCameraAvailable(context) },
    )

    AiTextContent(
        state = state,
        actions = AiTextActions(
            onTextChange = viewModel::onTextChange,
            onSuggest = viewModel::suggest,
            onManualEntry = viewModel::manualEntry,
            onClose = viewModel::requestClose,
            onConfirmExit = viewModel::confirmExit,
            onDismissExit = viewModel::dismissExit,
            onConfirmDiscard = viewModel::confirmDiscardSuggestion,
            onDismissDiscard = viewModel::dismissDiscardSuggestion,
            onNoticeConsumed = viewModel::consumeNotice,
            onDictate = dictate,
            onTakePhoto = receiptPickers.takePhoto,
            onPickFromGallery = receiptPickers.pickFromGallery,
            onSuggestReceipt = viewModel::suggestReceipt,
            onRemoveReceipt = viewModel::removeReceipt,
            onRetryReceipt = viewModel::suggestReceipt,
        ),
        review = { reviewing ->
            MovementFormScreen(
                familyId = familyId,
                familyName = familyName,
                currency = currency,
                // Cada revisión empieza con lo propuesto: la clave cambia con la sugerencia y el n.º de revisión.
                viewModelKey = "$viewModelKey-ai-review-${reviewing.suggestion.id}-${reviewing.opening}",
                onClose = viewModel::onReviewClosed,
                onInsufficientRole = onInsufficientRole,
                onCurrencyMismatch = onCurrencyMismatch,
                prefill = reviewing.prefill,
                submit = viewModel::confirm,
                onSaved = viewModel::onReviewSaved,
                onGone = viewModel::onReviewGone,
                onDiscardSuggestion = viewModel::requestDiscardSuggestion,
                transferAccess = transferAccess,
                submitTransfer = viewModel::confirmTransfer,
            )
        },
        modifier = modifier,
        dictationAvailable = dictationAvailable,
        cameraAvailable = cameraAvailable,
    )
}
