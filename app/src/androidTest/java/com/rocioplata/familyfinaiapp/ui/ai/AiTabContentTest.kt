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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.runtime.mutableStateOf
import com.rocioplata.familyfinaiapp.domain.assistant.Highlight
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.dashboard.MonthComparison
import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Variation
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.ui.dashboard.formatPercent
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import java.math.BigDecimal
import java.time.YearMonth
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

    private fun show(
        state: AiTabUiState,
        highlights: HighlightsUiState? = null,
        withAssistant: Boolean = false,
    ) = rule.setContent {
        FamilyFinAIAppTheme {
            AiTabContent(
                state = state,
                now = now,
                actions = AiTabActions(
                    onOpen = { calls += "open:$it" },
                    onDiscard = { calls += "discard:${it.id}" },
                    onConfirmDiscard = { calls += "confirm" },
                    onRetry = { calls += "retry" },
                    onOpenMovement = { calls += "movement:$it" },
                    onOpenAssistant = if (withAssistant) ({ calls += "assistant" }) else null,
                ),
                highlights = highlights,
            )
        }
    }

    private fun scrollTo(tag: String) = rule.onNodeWithTag("ai_tab_list").performScrollToNode(hasTestTag(tag))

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

    // --- Lo destacado del mes (018: T-05) ---

    private val month = YearMonth.of(2026, 12)
    private fun category(id: String, name: String) = Category(id, CategoryType.EXPENSE, name, null, CategoryStatus.ACTIVE, emptyList())
    private fun clp(amount: Long) = Money(amount, "CLP")
    private val food = category("c-food", "Comida")
    private val big = Movement(
        id = "m-big", type = MovementType.EXPENSE, amount = clp(90_000), categoryId = "c-home", tagId = null,
        paymentMethodId = "p-1", title = "Arriendo bodega", note = null, date = month.atDay(5), recordedBy = "u-1",
        createdAt = now,
    )
    private val items = listOf(
        Highlight.BudgetExceeded(food, spent = clp(120_000), limit = clp(100_000)),
        Highlight.MonthTotals(
            expenses = clp(150_000), income = clp(900_000),
            expenseComparison = MonthComparison(clp(150_000), clp(100_000), BigDecimal("50.0"), ChangeDirection.UP, ChangeOutcome.UNFAVORABLE),
            incomeComparison = null,
        ),
        Highlight.CategoryVariation(
            category("c-fun", "Ocio"), current = clp(40_000), previous = clp(100_000),
            variation = Variation(BigDecimal("-60.0"), ChangeDirection.DOWN, ChangeOutcome.FAVORABLE),
        ),
        Highlight.LargestExpense(big, category("c-home", "Hogar")),
    )

    @Test
    fun destacados_enOrden_conTextoDeDireccionAdemasDelColor() {
        show(AiTabUiState(pending = AiPendingState.Empty), HighlightsUiState.Content(items, isStale = false))

        rule.onNodeWithText("Lo destacado del mes").assertIsDisplayed()
        rule.onNodeWithTag("ai_highlight_0").assertTextContains("«Comida» superó su presupuesto", substring = true)
        rule.onNodeWithTag("ai_highlight_0").assertTextContains("Excedido en ${clp(20_000).formatted()}", substring = true)
        rule.onNodeWithTag("ai_highlight_1").assertTextContains("Gastos del mes: ${clp(150_000).formatted()}", substring = true)
        scrollTo("ai_highlight_2")
        rule.onNodeWithTag("ai_highlight_2").assertTextContains("«Ocio»: ${clp(40_000).formatted()} este mes", substring = true)
        // La dirección se lee como texto, no solo por el color del indicador.
        rule.onNodeWithContentDescription("Bajó ${formatPercent(BigDecimal("60.0"))} respecto del mes anterior", substring = true, useUnmergedTree = true).assertExists()
        rule.onNodeWithContentDescription("Subió ${formatPercent(BigDecimal("50.0"))} respecto del mes anterior", substring = true, useUnmergedTree = true).assertExists()
        scrollTo("ai_highlight_3")
        rule.onNodeWithTag("ai_highlight_3").assertTextContains("Mayor gasto: Arriendo bodega", substring = true)
        tag("ai_highlight_4").assertDoesNotExist()
    }

    @Test
    fun destacados_tocarElMayorGasto_abreElMovimiento_yLosDemasNoSeTocan() {
        show(AiTabUiState(pending = AiPendingState.Empty), HighlightsUiState.Content(items, isStale = false))

        tag("ai_highlight_0").assert(SemanticsMatcher.keyNotDefined(SemanticsActions.OnClick))
        scrollTo("ai_highlight_3")
        tag("ai_highlight_3").assert(
            SemanticsMatcher("onClickLabel Ver movimiento") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Ver movimiento" },
        )
        tag("ai_highlight_3").performClick()
        assertEquals(listOf("movement:m-big"), calls)
    }

    @Test
    fun destacados_vacio_cargando_noDisponible_yDatosAntiguos() {
        val state = mutableStateOf<HighlightsUiState>(HighlightsUiState.Empty(isStale = true))
        rule.setContent {
            FamilyFinAIAppTheme {
                AiTabContent(AiTabUiState(pending = AiPendingState.Empty), now, AiTabActions(), highlights = state.value)
            }
        }
        rule.onNodeWithText("Aún no hay nada destacado este mes.").assertIsDisplayed()
        tag("ai_highlights_stale").assertIsDisplayed()

        state.value = HighlightsUiState.Loading
        tag("ai_highlights_loading").assertIsDisplayed()

        state.value = HighlightsUiState.Unavailable
        tag("ai_highlights_unavailable").assertIsDisplayed()
        tag("ai_highlights_stale").assertDoesNotExist()
    }

    @Test
    fun preguntarAlAsistente_soloConAccion() {
        show(AiTabUiState(pending = AiPendingState.Empty), withAssistant = true)
        tag("ai_tab_ask").assertIsDisplayed().performClick()
        assertEquals(listOf("assistant"), calls)
    }

    @Test
    fun sinAccionDelAsistente_noHayBoton() {
        show(AiTabUiState(pending = AiPendingState.Empty))
        tag("ai_tab_ask").assertDoesNotExist()
    }
}
