package com.rocioplata.familyfinaiapp.ui.ai

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Contrato del diálogo de voz con `Intent` reales (T-04 de la 016, RF-01, RF-05, CA-07). */
@RunWith(AndroidJUnit4::class)
class RecognizeSpeechTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val contract = RecognizeSpeech()

    @Test
    fun elIntentPideTextoLibre_sinConexionSiSePuede_unaAlternativa_yElIdiomaDelDispositivo() {
        val intent = contract.createIntent(context, Unit)
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, intent.action)
        assertEquals(RecognizerIntent.LANGUAGE_MODEL_FREE_FORM, intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL))
        assertTrue(intent.getBooleanExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false))
        assertEquals(1, intent.getIntExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 0))
        assertEquals("Di el gasto o el ingreso", intent.getStringExtra(RecognizerIntent.EXTRA_PROMPT))
        // Sin idioma explícito, el reconocedor usa el del dispositivo (RF-05).
        assertFalse(intent.hasExtra(RecognizerIntent.EXTRA_LANGUAGE))
    }

    @Test
    fun conResultados_seReconoceLaPrimera() {
        val data = Intent().putStringArrayListExtra(
            RecognizerIntent.EXTRA_RESULTS,
            arrayListOf(" gasté 18500 en farmacia ", "gasté 18.500 en farmacia"),
        )
        assertEquals(DictationResult.Recognized("gasté 18500 en farmacia"), contract.parseResult(Activity.RESULT_OK, data))
    }

    @Test
    fun sinElExtraOSinIntent_noSeReconoce() {
        assertEquals(DictationResult.NotRecognized, contract.parseResult(Activity.RESULT_OK, Intent()))
        assertEquals(DictationResult.NotRecognized, contract.parseResult(Activity.RESULT_OK, null))
    }

    @Test
    fun cancelado() {
        assertEquals(DictationResult.Cancelled, contract.parseResult(Activity.RESULT_CANCELED, null))
    }
}
