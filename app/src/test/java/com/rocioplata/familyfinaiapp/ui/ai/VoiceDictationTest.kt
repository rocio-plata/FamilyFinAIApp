package com.rocioplata.familyfinaiapp.ui.ai

import android.app.Activity
import android.speech.RecognizerIntent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class VoiceDictationTest {
    @Test
    fun conUnaAlternativaSeReconoceRecortada() {
        assertEquals(
            DictationResult.Recognized("gasté 18500 en farmacia"),
            dictationResultOf(Activity.RESULT_OK, listOf("  gasté 18500 en farmacia ")),
        )
    }

    @Test
    fun conVariasAlternativasSeUsaLaPrimera() {
        assertEquals(
            DictationResult.Recognized("almuerzo 12500"),
            dictationResultOf(Activity.RESULT_OK, listOf("almuerzo 12500", "almuerzo 12.500", "a muerzo")),
        )
    }

    @Test
    fun sinAlternativasOConLaPrimeraEnBlancoNoSeReconoce() {
        assertEquals(DictationResult.NotRecognized, dictationResultOf(Activity.RESULT_OK, null))
        assertEquals(DictationResult.NotRecognized, dictationResultOf(Activity.RESULT_OK, emptyList()))
        assertEquals(DictationResult.NotRecognized, dictationResultOf(Activity.RESULT_OK, listOf("  ", "farmacia")))
    }

    @Test
    fun cancelarEsCancelledAunqueTraigaTexto() {
        assertEquals(DictationResult.Cancelled, dictationResultOf(Activity.RESULT_CANCELED, null))
        assertEquals(DictationResult.Cancelled, dictationResultOf(Activity.RESULT_CANCELED, listOf("farmacia")))
    }

    @Test
    fun cadaCodigoDeErrorDelReconocedorNoSeReconoce() {
        listOf(
            RecognizerIntent.RESULT_NO_MATCH,
            RecognizerIntent.RESULT_CLIENT_ERROR,
            RecognizerIntent.RESULT_SERVER_ERROR,
            RecognizerIntent.RESULT_NETWORK_ERROR,
            RecognizerIntent.RESULT_AUDIO_ERROR,
            99,
        ).forEach { code ->
            assertEquals("código $code", DictationResult.NotRecognized, dictationResultOf(code, listOf("farmacia")))
        }
    }

    @Test
    fun loReconocidoNoApareceEnToString() {
        assertFalse(DictationResult.Recognized("farmacia").toString().contains("farmacia"))
    }
}
