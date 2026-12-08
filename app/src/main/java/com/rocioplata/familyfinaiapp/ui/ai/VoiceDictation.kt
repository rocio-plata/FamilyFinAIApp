package com.rocioplata.familyfinaiapp.ui.ai

import android.app.Activity

/** Lo que devuelve el diálogo de voz del sistema, ya interpretado (RF-03, RF-07). */
sealed interface DictationResult {
    data class Recognized(val text: String) : DictationResult {
        // Lo dictado es texto de la persona: no debe aparecer en logs.
        override fun toString(): String = "Recognized(length=${text.length})"
    }

    /** La persona cerró el diálogo: no cambia nada y no se avisa. */
    data object Cancelled : DictationResult

    /** No se reconoció nada o el servicio falló: se avisa y el campo no cambia. */
    data object NotRecognized : DictationResult
}

/**
 * Interpreta la respuesta del diálogo de voz: se usa la primera alternativa (la más probable), recortada. Un `RESULT_OK`
 * sin texto y cualquier código de error de `RecognizerIntent` (`RESULT_NO_MATCH`, `RESULT_AUDIO_ERROR`, …) son
 * [DictationResult.NotRecognized].
 */
fun dictationResultOf(resultCode: Int, results: List<String>?): DictationResult = when (resultCode) {
    Activity.RESULT_CANCELED -> DictationResult.Cancelled
    Activity.RESULT_OK -> results?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        ?.let { DictationResult.Recognized(it) }
        ?: DictationResult.NotRecognized
    else -> DictationResult.NotRecognized
}
