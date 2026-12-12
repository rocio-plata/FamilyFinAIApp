package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.ai.AiReview
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.ui.movements.MovementPrefill

/** La cuota del día tal como se muestra (RF-03); la comparten la pestaña «IA» y «Escribir con IA». */
sealed interface AiUsageState {
    data object Loading : AiUsageState

    data class Known(val usage: AiUsage) : AiUsageState

    /** No se pudo consultar y no hay dato anterior: se muestra sin cifras y «Sugerir» sigue disponible. */
    data object Unknown : AiUsageState
}

val AiUsageState.isExhausted: Boolean get() = this is AiUsageState.Known && usage.isExhausted

/** Desde dónde se abrió la revisión: a dónde se vuelve al cerrarla o descartarla (RF-08, RF-10). */
enum class ReviewOrigin { TEXT, LIST }

/**
 * Sugerencia en revisión. [opening] cambia en cada revisión: es parte de la clave del ViewModel del formulario, así que
 * volver a abrir la misma sugerencia empieza con lo propuesto.
 */
data class AiReviewing(
    val suggestion: AiSuggestion,
    val prefill: MovementPrefill,
    val origin: ReviewOrigin,
    val opening: Int,
)

/**
 * Foto del recibo ya preparada, en vista previa (RF-02 de la 017). [id] cambia con cada foto: sirve de clave de la
 * miniatura. Solo vive en memoria.
 */
data class ReceiptDraft(val id: Int, val image: ReceiptImage) {
    override fun toString(): String = "ReceiptDraft(id=$id)"
}

/** Avisos de una sola vez de «Escribir con IA». */
sealed interface AiTextNotice {
    /**
     * [canRetryReceipt]: el fallo fue al enviar el recibo y es de conexión o del servicio, así que el aviso ofrece
     * «Reintentar» con la misma foto (CA-11 de la 017).
     */
    data class Failure(val failure: AiSuggestionFailure, val canRetryReceipt: Boolean = false) : AiTextNotice

    /** Se descartó la sugerencia y se volvió al texto. */
    data object Discarded : AiTextNotice

    /** La sugerencia en revisión ya no está (vencida, descartada o resuelta) y se volvió al texto. */
    data object Gone : AiTextNotice

    /** Se añadió lo dictado al campo; el aviso lo anuncia también TalkBack (RF-03, CA-10). */
    data object DictationAdded : AiTextNotice

    /** El servicio de voz no reconoció nada o falló; el campo no cambió (RF-07). */
    data object DictationFailed : AiTextNotice
}

/** Cómo termina la ruta «Escribir con IA»; quien la abrió decide a dónde ir y qué avisar. */
enum class AiTextExit {
    /** Cerrada sin más (atrás o «X», o la revisión abierta desde la lista se cerró sin confirmar). */
    Closed,

    /** Se confirmó la sugerencia y se guardó el movimiento (RF-07). */
    Saved,

    /** Se descartó una sugerencia abierta desde la lista (RF-08). */
    Discarded,

    /** La sugerencia abierta desde la lista ya no está (CA-14). */
    Gone,

    /** «Registrar a mano»: se cambia al alta de la 007 (RF-03). */
    ManualEntry,
}

/** Estado de «Escribir con IA» (RF-02, RF-03, RF-08, RF-10). Vive en el ViewModel; lo escrito no se guarda en disco. */
data class AiTextUiState(
    val text: String = "",
    val usage: AiUsageState = AiUsageState.Loading,
    val isSuggesting: Boolean = false,
    /** La sugerencia en curso es la del recibo (solo cambia dónde se ve el indicador; [isSuggesting] también es true). */
    val isSuggestingReceipt: Boolean = false,
    /** Revisión abierta encima del texto; nula mientras se escribe. */
    val reviewing: AiReviewing? = null,
    /** Se abrió desde la lista y aún se busca la sugerencia. */
    val isOpeningSuggestion: Boolean = false,
    /** Atrás con texto escrito: se pide confirmar que se descarta lo escrito. */
    val confirmingExit: Boolean = false,
    /** «Descartar sugerencia» en la revisión: se pide confirmar. */
    val confirmingDiscard: Boolean = false,
    val isDiscarding: Boolean = false,
    val notice: AiTextNotice? = null,
    /** Foto del recibo en vista previa (RF-02 de la 017); se conserva al volver de la revisión (RF-07). */
    val receipt: ReceiptDraft? = null,
    val isPreparingReceipt: Boolean = false,
    /** Archivo donde escribe la cámara abierta; sobrevive a recrear la actividad (CA-13 de la 017). */
    val pendingCaptureUri: String? = null,
) {
    val length: Int get() = text.length
    val isTooLong: Boolean get() = text.length > AiReview.MAX_TEXT_LENGTH
    /** El contador cuenta lo escrito tal cual: pasado de 500 no se envía aunque recortado cupiera. */
    val canSuggest: Boolean get() = AiReview.isValidText(text) && !isTooLong && !isSuggesting && !usage.isExhausted
    /** Dictar no consume cuota: solo se bloquea mientras se procesa una sugerencia o se prepara una foto (RF-06). */
    val canDictate: Boolean get() = !isSuggesting && !isPreparingReceipt

    /** «Recibo» (tomar o elegir otra foto): no mientras se prepara una foto o se procesa una sugerencia. */
    val canChooseReceipt: Boolean get() = !isSuggesting && !isPreparingReceipt

    /** «Sugerir desde el recibo» (RF-04 de la 017): comparte la cuota y la operación única con el texto. */
    val canSuggestReceipt: Boolean
        get() = receipt != null && !isSuggesting && !isPreparingReceipt && !usage.isExhausted

    override fun toString(): String =
        "AiTextUiState(length=$length, usage=$usage, isSuggesting=$isSuggesting, reviewing=${reviewing?.suggestion?.id}, " +
            "notice=$notice, receipt=$receipt, isPreparingReceipt=$isPreparingReceipt, " +
            "pendingCapture=${pendingCaptureUri != null})"
}
