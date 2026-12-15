package com.rocioplata.familyfinaiapp.ui.ai

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.Text
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollTo
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import java.io.ByteArrayOutputStream
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.ui.movements.MovementPrefill
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.Instant
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** «Escribir con IA» sin estado (T-12 de la 015, T-10 de la 017). */
@RunWith(AndroidJUnit4::class)
class AiTextContentTest {
    @get:Rule
    val rule = createComposeRule()

    @After
    fun closeKeyboard() = Espresso.closeSoftKeyboard()

    private val tomorrowMidnight = LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
    private fun usage(remaining: Int) = AiUsage(limit = 30, used = 30 - remaining, remaining = remaining, resetsAt = tomorrowMidnight)

    private val calls = mutableListOf<String>()

    private fun show(
        initial: AiTextUiState,
        dictationAvailable: Boolean = false,
        cameraAvailable: Boolean = false,
    ): (AiTextUiState) -> Unit {
        var state by mutableStateOf(initial)
        rule.setContent {
            FamilyFinAIAppTheme {
                AiTextContent(
                    state = state,
                    actions = AiTextActions(
                        onTextChange = { state = state.copy(text = it) },
                        onSuggest = { calls += "suggest" },
                        onManualEntry = { calls += "manual" },
                        onClose = { calls += "close" },
                        onConfirmDiscard = { calls += "discard" },
                        onNoticeConsumed = { state = state.copy(notice = null) },
                        onDictate = { calls += "dictate" },
                        onTakePhoto = { calls += "photo" },
                        onPickFromGallery = { calls += "gallery" },
                        onSuggestReceipt = { calls += "suggestReceipt" },
                        onRemoveReceipt = { calls += "remove" },
                        onRetryReceipt = { calls += "retry" },
                    ),
                    review = { Text("Revisión de ${it.suggestion.id}") },
                    dictationAvailable = dictationAvailable,
                    cameraAvailable = cameraAvailable,
                )
            }
        }
        return { state = it }
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    @Test
    fun contadorYSugerir_soloConDe1A500Caracteres() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17))))
        tag("ai_text_counter").assertTextContains("0/500")
        tag("ai_text_suggest").assertIsNotEnabled()

        tag("ai_text_field").performTextInput("   ")
        tag("ai_text_suggest").assertIsNotEnabled()

        tag("ai_text_field").performTextInput("a".repeat(497))
        tag("ai_text_counter").assertTextContains("500/500")
        tag("ai_text_counter").assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("500 de 500 caracteres")))
        // Con 500 caracteres el campo crece y, con el teclado abierto, «Sugerir» queda bajo el `imePadding`, fuera de la
        // vista. Cerrar el teclado no basta: Espresso vuelve antes de que termine la animación del `imePadding` y el
        // botón sigue recortado (límites visibles vacíos), así que el toque no llega. Se desplaza hasta él, como haría
        // la persona.
        tag("ai_text_suggest").assertIsEnabled().performScrollTo().performClick()
        assertEquals(listOf("suggest"), calls)

        tag("ai_text_field").performTextInput("b")
        tag("ai_text_counter").assertTextContains("501/500")
        tag("ai_text_hint").assertTextContains("Máximo 500 caracteres.")
        tag("ai_text_suggest").assertIsNotEnabled()
    }

    @Test
    fun muestraEjemploAvisoDePrivacidadYCuotaConRenovacion() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17))))
        tag("ai_text_hint").assertTextContains("Ejemplo", substring = true)
        tag("ai_text_privacy").assertTextContains("servicio externo de IA", substring = true)
        tag("ai_text_usage").assertTextContains("Te quedan 17 de 30 sugerencias hoy.", substring = true)
        tag("ai_text_usage").assertTextContains("Se renueva mañana a las", substring = true)
        tag("ai_text_usage").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
    }

    @Test
    fun cuotaAgotada_desactivaSugerirConElMotivoYOfreceRegistrarAMano() {
        show(AiTextUiState(text = "almuerzo 12500", usage = AiUsageState.Known(usage(0))))
        tag("ai_text_usage").assertTextContains("Ya usaste las 30 sugerencias de hoy.", substring = true)
        tag("ai_text_suggest").assertIsNotEnabled()
        // «Recibo» deja «Registrar a mano» más abajo: con el teclado abierto el toque llegaría al teclado.
        Espresso.closeSoftKeyboard()
        scrolled("ai_text_manual").assertIsEnabled().performClick()
        assertEquals(listOf("manual"), calls)
    }

    @Test
    fun cuotaDesconocida_loIndicaYPermiteSugerir() {
        show(AiTextUiState(text = "almuerzo 12500", usage = AiUsageState.Unknown))
        tag("ai_text_usage").assertTextContains("No se pudo consultar", substring = true)
        tag("ai_text_suggest").assertIsEnabled()
    }

    @Test
    fun sugiriendo_muestraElIndicadorYNoPermiteOtraAccion() {
        show(AiTextUiState(text = "almuerzo 12500", usage = AiUsageState.Known(usage(5)), isSuggesting = true))
        rule.onNodeWithText("Preparando la sugerencia…").assertIsDisplayed()
        tag("ai_text_suggest").assertIsNotEnabled()
        tag("ai_text_manual").assertIsNotEnabled()
        tag("ai_text_close").assertIsNotEnabled()
    }

    @Test
    fun avisos_seMuestranUnaVez() {
        val update = show(AiTextUiState(text = "xyz", usage = AiUsageState.Unknown))
        update(AiTextUiState(text = "xyz", usage = AiUsageState.Unknown, notice = AiTextNotice.Failure(AiSuggestionFailure.Unparseable)))
        rule.onNodeWithText("No se entendió el texto", substring = true).assertIsDisplayed()
        update(AiTextUiState(text = "xyz", usage = AiUsageState.Unknown, notice = AiTextNotice.Failure(AiSuggestionFailure.ProviderUnavailable)))
        rule.onNodeWithText("La IA no está disponible ahora", substring = true).assertIsDisplayed()
        update(AiTextUiState(text = "xyz", usage = AiUsageState.Unknown, notice = AiTextNotice.Discarded))
        rule.onNodeWithText("Sugerencia descartada.").assertIsDisplayed()
    }

    @Test
    fun atrasYCerrar_llamanAlCierre() {
        show(AiTextUiState())
        tag("ai_text_close").performClick()
        Espresso.closeSoftKeyboard()
        Espresso.pressBack()
        assertEquals(listOf("close", "close"), calls)
    }

    @Test
    fun conRevision_muestraElFormularioYLaConfirmacionDeDescartar() {
        val suggestion = AiSuggestion(
            id = "s-1", type = MovementType.EXPENSE, amount = Money(12_500, "CLP"), categoryId = null, tagId = null,
            date = LocalDate.now(), title = null, confidence = 0.5, expiresAt = Instant.now().plusSeconds(3600),
            input = SuggestionInput.Text("almuerzo"),
        )
        val reviewing = AiReviewing(suggestion, MovementPrefill.fromSuggestion(suggestion, "CLP", LocalDate.now()), ReviewOrigin.TEXT, 1)
        val update = show(AiTextUiState(text = "almuerzo", reviewing = reviewing, confirmingDiscard = true))
        rule.onNodeWithText("Revisión de s-1").assertIsDisplayed()
        tag("ai_text_screen").assertDoesNotExist()
        tag("ai_discard_dialog_confirm").performClick()
        assertEquals(listOf("discard"), calls)
        // Con el diálogo abierto la ventana principal no tiene el foco y el `@After` del teclado esperaría en vano.
        update(AiTextUiState(text = "almuerzo", reviewing = reviewing))
        rule.onNodeWithTag("ai_discard_dialog").assertDoesNotExist()
    }

    @Test
    fun conTextoAlSalir_pideConfirmar() {
        val update = show(AiTextUiState(text = "almuerzo", confirmingExit = true))
        rule.onNodeWithText("¿Descartar lo escrito?").assertIsDisplayed()
        rule.onNodeWithText("Seguir escribiendo").assertIsDisplayed()
        update(AiTextUiState(text = "almuerzo"))
        rule.onNodeWithTag("ai_text_exit_dialog").assertDoesNotExist()
    }

    // --- Dictado por voz (016) ---

    @Test
    fun conDictado_elBotonSeVe_llamaADictarYElAvisoHablaDeLaVoz() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17))), dictationAvailable = true)
        // La descripción está en el icono: se lee en el árbol combinado, como TalkBack.
        rule.onNodeWithTag("ai_text_dictate").assert(hasContentDescription("Dictar"))
        tag("ai_text_dictate")
            .assertIsDisplayed()
            .assertIsEnabled()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(listOf("dictate"), calls)
        tag("ai_text_privacy").assertTextContains("servicio de voz del dispositivo", substring = true)
    }

    @Test
    fun sinDictado_noHayBotonYElAvisoEsElDeLa015() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17))))
        tag("ai_text_dictate").assertDoesNotExist()
        tag("ai_text_privacy").assertTextContains(
            "Lo que escribas se envía a un servicio externo de IA para proponer el movimiento. No se guarda en este dispositivo.",
        )
    }

    @Test
    fun duranteUnaSugerencia_dictarEstaDesactivado_conLaCuotaAgotadaNo() {
        val update = show(AiTextUiState(text = "almuerzo", isSuggesting = true), dictationAvailable = true)
        tag("ai_text_dictate").assertIsNotEnabled()
        update(AiTextUiState(text = "almuerzo", usage = AiUsageState.Known(usage(0))))
        tag("ai_text_dictate").assertIsEnabled()
        tag("ai_text_suggest").assertIsNotEnabled()
    }

    @Test
    fun avisosDelDictado() {
        val update = show(AiTextUiState(), dictationAvailable = true)
        update(AiTextUiState(text = "almuerzo", notice = AiTextNotice.DictationAdded))
        rule.onNodeWithText("Se añadió lo dictado.").assertIsDisplayed()
        // Un aviso nuevo sustituye al anterior.
        update(AiTextUiState(text = "almuerzo", notice = AiTextNotice.DictationFailed))
        rule.onNodeWithText("No se entendió. Intenta de nuevo o escríbelo.").assertIsDisplayed()
    }

    // --- Recibo (017) ---

    private val receipt = ReceiptDraft(1, ReceiptImage(jpeg()))

    private fun jpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(60, 120, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
    }

    // Árbol combinado: el texto de un botón está en su nodo, como lo lee TalkBack.
    private fun scrolled(value: String) = rule.onNodeWithTag(value).performScrollTo()

    @Test
    fun recibo_conCamara_ofreceTomarFotoYGaleria() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17))), cameraAvailable = true)
        Espresso.closeSoftKeyboard()
        scrolled("ai_receipt_button").assertTextContains("Recibo").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithTag("ai_receipt_take_photo").assertTextContains("Tomar foto").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithTag("ai_receipt_pick_gallery").assertTextContains("Elegir de la galería").assertHeightIsAtLeast(48.dp)
        rule.onNodeWithTag("ai_receipt_take_photo").performClick()
        rule.onNodeWithTag("ai_receipt_menu").assertDoesNotExist()

        scrolled("ai_receipt_button").performClick()
        rule.onNodeWithTag("ai_receipt_pick_gallery").performClick()
        assertEquals(listOf("photo", "gallery"), calls)
    }

    @Test
    fun recibo_sinCamara_soloGaleria() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17))))
        Espresso.closeSoftKeyboard()
        scrolled("ai_receipt_button").performClick()
        rule.onNodeWithTag("ai_receipt_take_photo").assertDoesNotExist()
        rule.onNodeWithTag("ai_receipt_pick_gallery").performClick()
        assertEquals(listOf("gallery"), calls)
    }

    @Test
    fun avisoDePrivacidadDeLaImagen() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17))))
        scrolled("ai_receipt_privacy")
            .assertTextContains("se envía a un servicio externo de IA para leerla", substring = true)
            .assertTextContains("no se guarda en la galería", substring = true)
    }

    @Test
    fun vistaPrevia_conservaElTexto_yOfreceSugerirCambiarYQuitar() {
        show(AiTextUiState(text = "almuerzo", usage = AiUsageState.Known(usage(17)), receipt = receipt), cameraAvailable = true)
        Espresso.closeSoftKeyboard()
        tag("ai_text_field").assertTextContains("almuerzo")
        tag("ai_receipt_button").assertDoesNotExist()
        rule.onNodeWithTag("ai_receipt_thumbnail").assert(hasContentDescription("Foto del recibo"))

        scrolled("ai_receipt_suggest").assertTextContains("Sugerir desde el recibo").assertIsEnabled().performClick()
        scrolled("ai_receipt_change").assertHeightIsAtLeast(48.dp).performClick()
        rule.onNodeWithTag("ai_receipt_take_photo").assertIsDisplayed()
        rule.onNodeWithTag("ai_receipt_pick_gallery").performClick()
        scrolled("ai_receipt_remove").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf("suggestReceipt", "gallery", "remove"), calls)
    }

    @Test
    fun vistaPrevia_laMiniaturaSeAmplia() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(17)), receipt = receipt))
        Espresso.closeSoftKeyboard()
        scrolled("ai_receipt_thumbnail").performClick()
        rule.onNodeWithTag("receipt_photo_dialog").assertIsDisplayed()
        rule.onNodeWithTag("receipt_photo_close").performClick()
        rule.onNodeWithTag("receipt_photo_dialog").assertDoesNotExist()
    }

    @Test
    fun preparandoLaFoto_muestraElIndicadorYBloqueaReciboYDictar() {
        val update = show(AiTextUiState(usage = AiUsageState.Known(usage(17)), isPreparingReceipt = true), dictationAvailable = true)
        scrolled("ai_receipt_preparing")
        rule.onNodeWithText("Preparando la foto…").assertIsDisplayed()
        tag("ai_receipt_button").assertIsNotEnabled()
        tag("ai_text_dictate").assertIsNotEnabled()

        // Cambiando una foto que ya estaba en vista previa.
        update(AiTextUiState(usage = AiUsageState.Known(usage(17)), receipt = receipt, isPreparingReceipt = true))
        tag("ai_receipt_suggest").assertIsNotEnabled()
        tag("ai_receipt_change").assertIsNotEnabled()
        tag("ai_receipt_remove").assertIsEnabled()
    }

    @Test
    fun sugiriendoElRecibo_elIndicadorVaEnSuBotonYNadaSeRepite() {
        show(
            AiTextUiState(
                text = "almuerzo",
                usage = AiUsageState.Known(usage(17)),
                receipt = receipt,
                isSuggesting = true,
                isSuggestingReceipt = true,
            ),
            dictationAvailable = true,
        )
        scrolled("ai_receipt_suggest").assertIsNotEnabled()
        rule.onNodeWithText("Leyendo el recibo…").assertIsDisplayed()
        rule.onNodeWithText("Preparando la sugerencia…").assertDoesNotExist()
        tag("ai_receipt_change").assertIsNotEnabled()
        tag("ai_receipt_remove").assertIsNotEnabled()
        tag("ai_text_suggest").assertIsNotEnabled()
        tag("ai_text_dictate").assertIsNotEnabled()
        tag("ai_text_manual").assertIsNotEnabled()
    }

    @Test
    fun cuotaAgotada_sugerirDesdeElReciboDesactivadoConElMotivo() {
        show(AiTextUiState(usage = AiUsageState.Known(usage(0)), receipt = receipt))
        Espresso.closeSoftKeyboard()
        scrolled("ai_receipt_suggest").assertIsNotEnabled()
        scrolled("ai_receipt_exhausted").assertTextContains("Ya usaste las 30 sugerencias de hoy.", substring = true)
        scrolled("ai_receipt_change").assertIsEnabled()
        scrolled("ai_text_manual").assertIsEnabled().performClick()
        assertEquals(listOf("manual"), calls)
    }

    @Test
    fun falloAlEnviarElRecibo_ofreceReintentar() {
        val update = show(AiTextUiState(usage = AiUsageState.Known(usage(17)), receipt = receipt))
        // Con el teclado abierto el snackbar se mueve mientras aparece y el toque puede no llegar a la acción.
        Espresso.closeSoftKeyboard()
        update(
            AiTextUiState(
                usage = AiUsageState.Known(usage(17)),
                receipt = receipt,
                notice = AiTextNotice.Failure(AiSuggestionFailure.Network, canRetryReceipt = true),
            ),
        )
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Reintentar").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Reintentar").performClick()
        rule.waitForIdle()
        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun reciboIlegible_avisaSinReintentar() {
        val update = show(AiTextUiState(usage = AiUsageState.Known(usage(17)), receipt = receipt))
        update(
            AiTextUiState(
                usage = AiUsageState.Known(usage(17)),
                receipt = receipt,
                notice = AiTextNotice.Failure(AiSuggestionFailure.UnreadableReceipt),
            ),
        )
        rule.onNodeWithText("No se pudo leer el recibo", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertDoesNotExist()
    }

    @Test
    fun alSalirConFoto_elDialogoNombraLaFoto() {
        val update = show(AiTextUiState(receipt = receipt, confirmingExit = true))
        rule.onNodeWithText("¿Descartar la foto del recibo?").assertIsDisplayed()
        rule.onNodeWithText("Seguir aquí").assertIsDisplayed()
        update(AiTextUiState(text = "almuerzo", receipt = receipt, confirmingExit = true))
        rule.onNodeWithText("¿Descartar lo escrito y la foto?").assertIsDisplayed()
        update(AiTextUiState(text = "almuerzo", receipt = receipt))
        rule.onNodeWithTag("ai_text_exit_dialog").assertDoesNotExist()
    }
}
