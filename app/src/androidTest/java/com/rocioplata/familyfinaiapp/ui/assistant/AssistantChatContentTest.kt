package com.rocioplata.familyfinaiapp.ui.assistant

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFact
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.ui.ai.AiUsageState
import com.rocioplata.familyfinaiapp.ui.dashboard.formatPercent
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Chat del Asistente sin estado (T-10 de la 018). */
@RunWith(AndroidJUnit4::class)
class AssistantChatContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val calls = mutableListOf<String>()
    private val usage = AiUsage(30, 7, 23, Instant.now().plusSeconds(3_600))
    private val known = AiUsageState.Known(usage)
    private fun clp(amount: Long) = Money(amount, "CLP")

    private fun fact(label: String, amount: Long, limit: Long? = null, percentage: String? = null) = AssistantFact(
        label = label, amount = clp(amount), limit = limit?.let(::clp), percentage = percentage?.let(::BigDecimal),
        from = LocalDate.of(2026, 12, 1), to = LocalDate.of(2026, 12, 12), type = MovementType.EXPENSE,
        categoryId = null, tagId = null, paymentMethodId = null, memberId = null,
    )

    private val actions = AssistantChatActions(
        onBack = { calls += "back" },
        onInputChange = { calls += "input:$it" },
        onSend = { calls += "send" },
        onExample = { calls += "example:$it" },
        onRetry = { calls += "retry" },
        onDictate = { calls += "dictate" },
    )

    private fun show(state: AssistantChatUiState, dictation: Boolean = false) = rule.setContent {
        FamilyFinAIAppTheme { AssistantChatContent(state, actions, dictationAvailable = dictation) }
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    @Test
    fun vacio_explicacionEjemplosYAviso_yElEjemploNoSeEnvia() {
        show(AssistantChatUiState(usage = known))

        tag("assistant_intro").assertIsDisplayed()
        rule.onNodeWithText("¿Cuánto gastamos este mes?").assertIsDisplayed()
        rule.onNodeWithText("¿En qué categoría gastamos más?").assertIsDisplayed()
        rule.onNodeWithText("¿Cómo van los presupuestos?").assertIsDisplayed()
        tag("assistant_messages").performScrollToNode(hasTestTag("assistant_privacy"))
        tag("assistant_privacy").assertTextContains("servicio externo de IA", substring = true)
        tag("assistant_usage").assertTextContains("Te quedan 23 de 30 usos de IA hoy", substring = true)
        tag("assistant_field").assertIsNotFocused()
        tag("assistant_send").assertIsNotEnabled()

        tag("assistant_messages").performScrollToNode(hasTestTag("assistant_example_3"))
        tag("assistant_example_3").performClick()
        assertEquals(listOf("example:¿Dónde podemos gastar menos?"), calls)
    }

    @Test
    fun conversacion_conCifrasFormateadas_yDescripcionesDeQuienHabla() {
        val answer = AssistantAnswer(
            "Este mes llevan gastos en Supermercado.",
            listOf(
                fact("Gastos en Supermercado", 286_450),
                fact("Presupuesto de Comida", 285_000, limit = 300_000, percentage = "95.0"),
                fact("Variación de Ocio", 40_000, percentage = "-12.3"),
            ),
            usage,
        )
        show(
            AssistantChatUiState(
                messages = listOf(ChatMessage.User(0, "¿Cuánto gastamos?"), ChatMessage.Assistant(1, answer)),
                usage = known,
            ),
        )

        tag("assistant_intro").assertDoesNotExist()
        rule.onNodeWithText("Este mes llevan gastos en Supermercado.", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText(clp(286_450).formatted(), useUnmergedTree = true).assertIsDisplayed()
        val budget = "${clp(285_000).formatted()} de ${clp(300_000).formatted()} · ${formatPercent(BigDecimal("95.0"))}"
        rule.onNodeWithText(budget, useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("${clp(40_000).formatted()} · −${formatPercent(BigDecimal("12.3"))}", useUnmergedTree = true)
            .assertIsDisplayed()
        rule.onNodeWithContentDescription("Tú: ¿Cuánto gastamos?").assertIsDisplayed()
        rule.onNodeWithContentDescription("Asistente: Este mes llevan gastos", substring = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, androidx.compose.ui.semantics.LiveRegionMode.Polite))
        rule.onNodeWithContentDescription("Gastos en Supermercado: ${clp(286_450).formatted()}", substring = true).assertExists()
    }

    @Test
    fun respuestaSinCifras_soloTexto() {
        val answer = AssistantAnswer("Solo respondo sobre las finanzas de la familia.", emptyList(), usage)
        show(AssistantChatUiState(messages = listOf(ChatMessage.User(0, "¿Qué hora es?"), ChatMessage.Assistant(1, answer))))
        rule.onNodeWithText("Solo respondo sobre las finanzas de la familia.", useUnmergedTree = true).assertIsDisplayed()
        tag("assistant_fact_1_0").assertDoesNotExist()
    }

    @Test
    fun conPreguntaEnCurso_indicadorYCampoYEnviarYDictarDeshabilitados() {
        show(
            AssistantChatUiState(messages = listOf(ChatMessage.User(0, "¿Cuánto?")), pending = "¿Cuánto?", usage = known),
            dictation = true,
        )
        tag("assistant_thinking").assertIsDisplayed()
        rule.onNodeWithText("Pensando…", useUnmergedTree = true).assertIsDisplayed()
        tag("assistant_field").assertIsNotEnabled()
        tag("assistant_send").assertIsNotEnabled()
        tag("assistant_dictate").assertIsNotEnabled()
    }

    @Test
    fun cuotaAgotada_noSePuedeEnviar_yDiceCuandoSeRenueva() {
        show(AssistantChatUiState(input = "¿Cuánto gastamos?", usage = AiUsageState.Known(usage.copy(used = 30, remaining = 0))))
        tag("assistant_send").assertIsNotEnabled()
        tag("assistant_usage").assertTextContains("Ya usaste los 30 usos de IA de hoy.", substring = true)
        tag("assistant_usage").assertTextContains("Se renueva", substring = true)
    }

    @Test
    fun enviar_conElBotonYDesdeElTeclado() {
        show(AssistantChatUiState(input = "¿Cuánto gastamos?", usage = known))
        tag("assistant_send").assertIsEnabled().performClick()
        rule.onNodeWithTag("assistant_field").performImeAction()
        assertEquals(listOf("send", "send"), calls)
        tag("assistant_counter").assertTextContains("17/500")
    }

    @Test
    fun dictar_soloSiEstaDisponible() {
        val dictation = mutableStateOf(false)
        rule.setContent {
            FamilyFinAIAppTheme {
                AssistantChatContent(AssistantChatUiState(usage = known), actions, dictationAvailable = dictation.value)
            }
        }
        tag("assistant_dictate").assertDoesNotExist()
        dictation.value = true
        tag("assistant_dictate").performClick()
        assertEquals(listOf("dictate"), calls)
    }

    @Test
    fun avisoConReintentar() {
        show(
            AssistantChatUiState(
                input = "¿Cuánto?",
                usage = known,
                notice = AssistantChatNotice.Failure(AssistantFailure.ProviderUnavailable),
            ),
        )
        rule.onNodeWithText("El Asistente no está disponible ahora.", substring = true).assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()
        rule.waitUntil(2_000) { "retry" in calls }
    }

    @Test
    fun atras() {
        show(AssistantChatUiState(usage = known))
        tag("assistant_back").performClick()
        assertEquals(listOf("back"), calls)
    }
}
