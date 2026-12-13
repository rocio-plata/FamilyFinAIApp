package com.rocioplata.familyfinaiapp.ui.ai

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.annotation.StringRes
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import com.rocioplata.familyfinaiapp.R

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

/**
 * Diálogo de reconocimiento de voz del sistema (RF-01, RF-05): la app no graba ni recibe audio y no necesita permisos.
 * Sin `EXTRA_LANGUAGE` el reconocedor usa el idioma del dispositivo; sin conexión se prefiere el modelo local si lo hay.
 */
/** [prompt] es el texto de ayuda del diálogo; el chat del Asistente (018) usa el suyo. */
class RecognizeSpeech(@StringRes private val prompt: Int = R.string.ai_dictation_prompt) :
    ActivityResultContract<Unit, DictationResult>() {
    override fun createIntent(context: Context, input: Unit): Intent = speechIntent()
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, context.getString(prompt))

    override fun parseResult(resultCode: Int, intent: Intent?): DictationResult =
        dictationResultOf(resultCode, intent?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS))
}

/**
 * Hay alguna actividad que atienda el diálogo de voz (RF-02). Requiere la consulta `<queries>` del manifiesto para ver los
 * paquetes de voz; el servicio se puede desactivar con la app abierta, así que se vuelve a consultar al volver.
 */
fun isSpeechRecognitionAvailable(context: Context): Boolean = context.packageManager
    .queryIntentActivities(speechIntent(), PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
    .isNotEmpty()

/**
 * Acción «Dictar»: abre el diálogo de voz y entrega el resultado a [onResult]. El registro del lanzador sobrevive a
 * recrear la actividad, así que un resultado que llegue después se entrega igual (CA-09). Si el servicio desapareció
 * entre la consulta y el toque, se avisa como un fallo y se llama a [onUnavailable] para volver a consultar.
 */
@Composable
fun rememberDictateAction(
    onResult: (DictationResult) -> Unit,
    onUnavailable: () -> Unit,
    @StringRes prompt: Int = R.string.ai_dictation_prompt,
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(RecognizeSpeech(prompt), onResult)
    return {
        try {
            launcher.launch(Unit)
        } catch (_: ActivityNotFoundException) {
            onResult(DictationResult.NotRecognized)
            onUnavailable()
        }
    }
}

private fun speechIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
