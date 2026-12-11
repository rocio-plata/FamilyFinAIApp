package com.rocioplata.familyfinaiapp.ui.ai

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Pestaña «IA» sin estado (T-13 de la 015). */
@RunWith(AndroidJUnit4::class)
class AiTabContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val now = Instant.parse("2026-12-08T15:00:00Z")
    private val usage = AiUsage(30, 3, 27, now.plusSeconds(12 * 3600))
    private val calls = mutableListOf<String>()

    private fun suggestion(id: String, minutes: Long, text: String = "texto $id") = AiSuggestion(
        id = id, type = MovementType.EXPENSE, amount = Money(12_500, "CLP"), categoryId = null, tagId = null,
        date = LocalDate.of(2026, 12, 8), title = null, confidence = 0.5, expiresAt = now.plusSeconds(minutes * 60),
        input = SuggestionInput.Text(text),
    )

    private fun show(state: AiTabUiState) = rule.setContent {
        FamilyFinAIAppTheme {
            AiTabContent(
                state = state,
                now = now,
                actions = AiTabActions(
                    onOpen = { calls += "open:$it" },
                    onDiscard = { calls += "discard:${it.id}" },
                    onConfirmDiscard = { calls += "confirm" },
                    onRetry = { calls += "retry" },
                ),
            )
        }
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    @Test
    fun cargando_yCuota() {
        show(AiTabUiState(usage = AiUsageState.Known(usage)))
        tag("ai_tab_loading").assertIsDisplayed()
        tag("ai_tab_usage").assertTextContains("Te quedan 27 de 30 sugerencias hoy.", substring = true)
        tag("ai_tab_usage").assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, androidx.compose.ui.semantics.LiveRegionMode.Polite))
    }

    @Test
    fun vacia_invitaAUsarElMas() {
        show(AiTabUiState(pending = AiPendingState.Empty))
        rule.onNodeWithText("Toca «+»", substring = true).assertIsDisplayed()
    }

    @Test
    fun error_ofreceReintentar() {
        show(AiTabUiState(pending = AiPendingState.Error(AiSuggestionFailure.Offline)))
        rule.onNodeWithText("Necesitas conexión para ver tus sugerencias pendientes.").assertIsDisplayed()
        tag("ai_tab_retry").performClick()
        assertEquals(listOf("retry"), calls)
    }

    @Test
    fun lista_muestraTextoMontoYTiempoRestanteYOcultaLasVencidas() {
        show(
            AiTabUiState(
                pending = AiPendingState.Content(
                    listOf(suggestion("a", 125, "almuerzo 12500 ayer"), suggestion("b", 20), suggestion("vencida", 0)),
                ),
            ),
        )
        rule.onNodeWithText("almuerzo 12500 ayer").assertIsDisplayed()
        rule.onNodeWithText("Vence en 2 horas").assertIsDisplayed()
        rule.onNodeWithText("Vence en 20 minutos").assertIsDisplayed()
        tag("ai_tab_row_vencida").assertDoesNotExist()
        // Tocar la fila la abre; TalkBack lee «Revisar» como acción.
        tag("ai_tab_row_a").assert(
            SemanticsMatcher("onClickLabel Revisar") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Revisar" },
        )
        tag("ai_tab_row_a").performClick()
        rule.onNodeWithContentDescription("Descartar la sugerencia «almuerzo 12500 ayer»").performClick()
        assertEquals(listOf("open:a", "discard:a"), calls)
    }

    @Test
    fun reciboJuntoATexto_seIdentificaPorElComercio() {
        val receipt = suggestion("r", 60).copy(input = SuggestionInput.Receipt("Lider"))
        show(AiTabUiState(pending = AiPendingState.Content(listOf(suggestion("a", 90, "almuerzo 12500"), receipt))))

        rule.onNodeWithText("almuerzo 12500").assertIsDisplayed()
        rule.onNodeWithText("Recibo · Lider").assertIsDisplayed()
        rule.onNodeWithContentDescription("Descartar la sugerencia «Recibo · Lider»").performClick()
        tag("ai_tab_row_r").performClick()
        assertEquals(listOf("discard:r", "open:r"), calls)
    }

    @Test
    fun descartando_desactivaLasAcciones() {
        show(AiTabUiState(pending = AiPendingState.Content(listOf(suggestion("a", 60), suggestion("b", 90))), busyId = "a"))
        tag("ai_tab_discard_b").assertIsNotEnabled()
        tag("ai_tab_row_b").assertIsNotEnabled()
    }

    @Test
    fun confirmacionDeDescartar() {
        val a = suggestion("a", 60)
        show(AiTabUiState(pending = AiPendingState.Content(listOf(a)), confirmingDiscard = a))
        rule.onNodeWithText("¿Descartar la sugerencia?").assertIsDisplayed()
        tag("ai_tab_discard_confirm").performClick()
        assertEquals(listOf("confirm"), calls)
    }

    @Test
    fun aviso_seMuestra() {
        show(AiTabUiState(pending = AiPendingState.Empty, notice = AiTabNotice.Discarded))
        rule.onNodeWithText("Sugerencia descartada.").assertIsDisplayed()
    }
}
