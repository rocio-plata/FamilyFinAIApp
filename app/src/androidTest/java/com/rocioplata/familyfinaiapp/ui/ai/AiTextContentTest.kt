package com.rocioplata.familyfinaiapp.ui.ai

import androidx.compose.material3.Text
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

/** «Escribir con IA» sin estado (T-12 de la 015). */
@RunWith(AndroidJUnit4::class)
class AiTextContentTest {
    @get:Rule
    val rule = createComposeRule()

    @After
    fun closeKeyboard() = Espresso.closeSoftKeyboard()

    private val tomorrowMidnight = LocalDate.now().plusDays(1).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant()
    private fun usage(remaining: Int) = AiUsage(limit = 30, used = 30 - remaining, remaining = remaining, resetsAt = tomorrowMidnight)

    private val calls = mutableListOf<String>()

    private fun show(initial: AiTextUiState, dictationAvailable: Boolean = false): (AiTextUiState) -> Unit {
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
                    ),
                    review = { Text("Revisión de ${it.suggestion.id}") },
                    dictationAvailable = dictationAvailable,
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
        // Con 500 caracteres el campo crece y el teclado tapa «Sugerir»: el toque llegaría al teclado.
        Espresso.closeSoftKeyboard()
        tag("ai_text_suggest").assertIsEnabled().performClick()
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
        tag("ai_text_manual").assertIsEnabled().performClick()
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
        show(AiTextUiState(text = "almuerzo", reviewing = reviewing, confirmingDiscard = true))
        rule.onNodeWithText("Revisión de s-1").assertIsDisplayed()
        tag("ai_text_screen").assertDoesNotExist()
        tag("ai_discard_dialog_confirm").performClick()
        assertEquals(listOf("discard"), calls)
    }

    @Test
    fun conTextoAlSalir_pideConfirmar() {
        show(AiTextUiState(text = "almuerzo", confirmingExit = true))
        rule.onNodeWithText("¿Descartar lo escrito?").assertIsDisplayed()
        rule.onNodeWithText("Seguir escribiendo").assertIsDisplayed()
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
}
