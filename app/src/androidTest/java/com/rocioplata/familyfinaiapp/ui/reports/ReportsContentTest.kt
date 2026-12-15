package com.rocioplata.familyfinaiapp.ui.reports

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.variationOf
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.reports.ComparisonStatus
import com.rocioplata.familyfinaiapp.domain.reports.FilterOption
import com.rocioplata.familyfinaiapp.domain.reports.GroupKey
import com.rocioplata.familyfinaiapp.domain.reports.Report
import com.rocioplata.familyfinaiapp.domain.reports.ReportComparison
import com.rocioplata.familyfinaiapp.domain.reports.ReportFilterOptions
import com.rocioplata.familyfinaiapp.domain.reports.ReportGroup
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import com.rocioplata.familyfinaiapp.domain.reports.TrendPoint
import com.rocioplata.familyfinaiapp.domain.reports.TrendValue
import com.rocioplata.familyfinaiapp.ui.dashboard.formatPercent
import com.rocioplata.familyfinaiapp.ui.movements.DayGroup
import com.rocioplata.familyfinaiapp.ui.movements.MemberLabel
import com.rocioplata.familyfinaiapp.ui.movements.MovementRow
import com.rocioplata.familyfinaiapp.ui.movements.formatMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatShortMonth
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

/** Pantalla de «Reportes» sin estado (CA-01, CA-04, CA-05, CA-08, CA-12). */
class ReportsContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val dec = YearMonth.of(2026, 12)
    private val nov = YearMonth.of(2026, 11)
    private val clicks = mutableListOf<String>()

    private fun money(amount: Long) = Money(amount, "CLP")

    private fun comparison(current: Long, compared: Long): ReportComparison {
        val variation = variationOf(money(current), money(compared), higherIsBetter = false)
        val up = current > compared
        return ReportComparison(
            money(current), money(compared), money(current - compared), variation,
            direction = if (up) ChangeDirection.UP else ChangeDirection.DOWN,
            outcome = if (up) ChangeOutcome.UNFAVORABLE else ChangeOutcome.FAVORABLE,
        )
    }

    private val food = ReportGroup(
        GroupKey.OfCategory("food"), "Comestibles", null, false, money(1_500), BigDecimal("27.3"), comparison(1_500, 3_000),
    )
    private val services = ReportGroup(
        GroupKey.OfCategory("services"), "Servicios", null, true, money(4_000), BigDecimal("72.7"), comparison(4_000, 0),
    )

    private val trend = ReportTrend(
        listOf(
            TrendPoint(YearMonth.of(2026, 10), TrendValue.NoData, isPartial = false),
            TrendPoint(nov, TrendValue.Amount(money(3_000)), isPartial = false),
            TrendPoint(dec, TrendValue.Amount(money(5_500)), isPartial = true),
        ),
    )

    private fun content(
        groups: List<ReportGroup> = listOf(services, food),
        comparisonStatus: ComparisonStatus = ComparisonStatus.Available(comparison(5_500, 3_000), lastDay = 4),
        isMonthEmpty: Boolean = false,
        isFilterEmpty: Boolean = false,
        isComparisonLoading: Boolean = false,
        trend: ReportTrend = this.trend,
    ) = ReportsContentState.Content(
        Report(money(5_500), groups, comparisonStatus, isMonthEmpty, isFilterEmpty),
        isStale = false,
        isRefreshing = false,
        isComparisonLoading = isComparisonLoading,
        trend = trend,
    )

    private val options = ReportFilterOptions(
        categories = listOf(
            FilterOption("food", "Comestibles", isSelected = true),
            FilterOption("services", "Servicios", isArchived = true),
        ),
        tags = listOf(FilterOption(null, null)),
        paymentMethods = listOf(FilterOption("cash", "Efectivo"), FilterOption(null, null, isSelected = true)),
    )

    private fun show(
        content: ReportsContentState = content(),
        filterOptions: ReportFilterOptions = ReportFilterOptions(),
        isFilterSheetOpen: Boolean = false,
        amountList: ReportAmountList? = null,
        canGoNext: Boolean = false,
    ) {
        val state = ReportsUiState(
            month = dec, canGoNext = canGoNext, isCurrentMonth = true, comparedMonth = nov, canGoNextCompared = false,
            type = MovementType.EXPENSE, grouping = ReportGrouping.CATEGORY, content = content,
            filterOptions = filterOptions, isFilterSheetOpen = isFilterSheetOpen, amountList = amountList,
        )
        rule.setContent {
            FamilyFinAIAppTheme {
                ReportsContent(
                    state = state,
                    onPreviousMonth = { clicks += "previous" },
                    onNextMonth = { clicks += "next" },
                    onCurrentMonth = { clicks += "current" },
                    onTypeSelected = { clicks += "type $it" },
                    onGroupingSelected = { clicks += "grouping $it" },
                    onRetry = { clicks += "retry" },
                    onPreviousComparedMonth = { clicks += "compare previous" },
                    onNextComparedMonth = { clicks += "compare next" },
                    onTrendRangeSelected = { clicks += "range $it" },
                    filterActions = ReportFilterActions(
                        onOpen = { clicks += "filters" },
                        onClose = { clicks += "close filters" },
                        onClear = { clicks += "clear" },
                        onToggleCategory = { clicks += "category $it" },
                        onToggleTag = { clicks += "tag $it" },
                        onTogglePaymentMethod = { clicks += "method $it" },
                    ),
                    onOpenAmount = { clicks += "open ${it?.name}" },
                    onCloseAmount = { clicks += "close amount" },
                    onMovementClick = { clicks += "movement $it" },
                )
            }
        }
    }

    private fun scrollTo(tag: String) = rule.onNodeWithTag("reports_screen").performScrollToNode(hasTestTag(tag))

    private fun node(tag: String) = rule.onNodeWithTag(tag)

    /** El nodo (con sus descendientes ya combinados) contiene todos los textos. */
    private fun assertTexts(tag: String, vararg texts: String) {
        scrollTo(tag)
        texts.forEach { node(tag).assertTextContains(it, substring = true) }
    }

    @Test
    fun cargandoYError_conservanLaSeleccion_yReintentarAvisa() {
        show(content = ReportsContentState.Error)

        node("reports_month_label").assertTextContains(formatMonth(dec))
        scrollTo("reports_retry")
        node("reports_retry").performClick()

        assertEquals(listOf("retry"), clicks)
    }

    @Test
    fun cargandoMuestraElIndicador() {
        show(content = ReportsContentState.Loading)

        scrollTo("reports_loading")
        node("reports_loading").assertIsDisplayed()
    }

    @Test
    fun tipoYAgrupacionEstanMarcados_yNoSePasaDelMesActual() {
        show()

        node("reports_type_EXPENSE").assertIsSelected().assertHeightIsAtLeast(48.dp)
        node("reports_type_INCOME").assertIsNotSelected().performClick()
        node("reports_grouping_CATEGORY").assertIsSelected()
        node("reports_grouping_TAG").performClick()
        node("reports_next_month").assertIsNotEnabled()
        node("reports_previous_month").performClick()
        // El callback llega tras la salida de la transición (020, RF-08).
        rule.waitForIdle()

        assertEquals(listOf("type INCOME", "grouping TAG", "previous"), clicks)
    }

    // --- Cambiar de mes deslizando (020) ---

    private fun swipeOn(tag: String, fromX: Float, toX: Float, yDp: Float? = null) {
        rule.onNodeWithTag(tag).performTouchInput {
            val y = yDp?.dp?.toPx() ?: centerY
            swipe(Offset(width * fromX, y), Offset(width * toX, y), 200)
        }
        rule.waitForIdle()
    }

    @Test
    fun deslizar_cambiaElMesElegidoEnAmbosSentidos_yNoElComparado() {
        show(canGoNext = true)

        swipeOn("reports_screen", 0.1f, 0.9f, yDp = 160f)
        swipeOn("reports_screen", 0.9f, 0.1f, yDp = 160f)

        assertEquals(listOf("previous", "next"), clicks)
    }

    @Test
    fun deslizar_enElMesEnCursoNoAvanza() {
        show(canGoNext = false)

        swipeOn("reports_screen", 0.9f, 0.1f, yDp = 160f)

        assertEquals(emptyList<String>(), clicks)
    }

    @Test
    fun deslizarSobreElGraficoLoDesplazaSinCambiarDeMes() {
        show(canGoNext = true)
        scrollTo("reports_trend_chart")

        swipeOn("reports_trend_chart", 0.1f, 0.9f)
        swipeOn("reports_trend_chart", 0.9f, 0.1f)

        assertEquals(emptyList<String>(), clicks)
    }

    @Test
    fun enLaListaDeUnMontoDeslizarNoCambiaDeMes() {
        show(
            canGoNext = true,
            amountList = ReportAmountList(
                food, money(1_500), listOf(DayGroup(LocalDate.of(2026, 12, 2), money(-1_500), listOf(row))),
            ),
        )

        swipeOn("movement_row_m-1", 0.1f, 0.9f)
        swipeOn("movement_row_m-1", 0.9f, 0.1f)

        // Deslizar sobre una fila la toca, como antes de la 020; lo que importa es que el mes no cambia.
        assertEquals(emptyList<String>(), clicks.filter { it == "previous" || it == "next" })
    }

    @Test
    fun cadaMontoSeLeeEnteroConSuComparacion_yAlTocarloSeAbre() {
        show()
        val month = formatShortMonth(nov)

        assertTexts("reports_total", money(5_500).formatted(), money(3_000).formatted(), month, "Subió")
        node("reports_total").performClick()
        assertTexts(
            "reports_group_category_food",
            "Comestibles", formatPercent(BigDecimal("27.3")), money(1_500).formatted(), "Bajó",
        )
        node("reports_group_category_food").performClick()
        // Con base cero no hay porcentaje, y lo archivado se dice.
        assertTexts("reports_group_category_services", "Archivada", "sin porcentaje", month)

        assertEquals(listOf("open null", "open Comestibles"), clicks)
    }

    @Test
    fun avisaDelCorteAHoy_yElMesComparadoSePuedeCambiar() {
        show()

        scrollTo("reports_compare_up_to_day")
        node("reports_compare_up_to_day").assertTextContains("día 4", substring = true)
        scrollTo("reports_compare_previous_month")
        node("reports_compare_previous_month").performClick()
        node("reports_compare_next_month").assertIsNotEnabled()

        assertEquals(listOf("compare previous"), clicks)
    }

    @Test
    fun mesComparadoSinDatos_ofreceReintentar() {
        show(content = content(listOf(food.copy(comparison = null)), ComparisonStatus.NoData))

        scrollTo("reports_compare_no_data")
        node("reports_compare_no_data").assertTextContains(formatMonth(nov), substring = true)
        scrollTo("reports_compare_retry")
        node("reports_compare_retry").performClick()
        node("reports_total_comparison").assertDoesNotExist()

        assertEquals(listOf("retry"), clicks)
    }

    @Test
    fun mesComparadoCargando_oEnOtraMoneda_seIndica() {
        show(content = content(comparisonStatus = ComparisonStatus.OtherCurrency))

        scrollTo("reports_compare_currency")
        node("reports_compare_currency").assertTextContains("otra moneda", substring = true)
        node("reports_compare_retry").assertDoesNotExist()
    }

    @Test
    fun mesVacioYSinCoincidenciasSeDistinguen() {
        show(content = content(groups = emptyList(), isFilterEmpty = true))

        scrollTo("reports_filter_empty")
        node("reports_filter_empty_clear").performClick()
        node("reports_empty").assertDoesNotExist()

        assertEquals(listOf("clear"), clicks)
    }

    @Test
    fun losFiltrosActivosSeVenYSeQuitan() {
        show(filterOptions = options)

        node("reports_filters").assertTextContains("(2)", substring = true).performClick()
        node("reports_active_category_food").performClick()
        node("reports_active_method_null").assertTextContains("Sin medio de pago").performClick()
        node("reports_filters_clear").performClick()

        assertEquals(listOf("filters", "category food", "method null", "clear"), clicks)
    }

    @Test
    fun laHojaMarcaLoElegidoYDevuelveCadaValor() {
        show(filterOptions = options, isFilterSheetOpen = true)

        node("reports_option_category_food").assertIsOn().assertHeightIsAtLeast(48.dp)
        node("reports_option_category_services").assertIsOff().assertTextContains("Archivada").performClick()
        node("reports_option_tag_null").performScrollTo().performClick()
        node("reports_sheet_done").performClick()

        assertEquals(listOf("category services", "tag null", "close filters"), clicks)
    }

    private val row = MovementRow(
        "m-1", MovementType.EXPENSE, "Verduras", money(1_500), "Comestibles", null, null, "Efectivo", MemberLabel.You(null, null),
    )

    @Test
    fun laListaDeUnMontoMuestraSusMovimientos_yVuelveConLaFlechaOConAtras() {
        show(
            amountList = ReportAmountList(
                food, money(1_500), listOf(DayGroup(LocalDate.of(2026, 12, 2), money(-1_500), listOf(row))),
            ),
        )

        node("reports_screen").assertDoesNotExist()
        rule.onNodeWithTag("reports_amount_total", useUnmergedTree = true).assertTextContains(money(1_500).formatted())
        node("movement_row_m-1").performClick()
        node("reports_amount_back").performClick()
        pressBack()
        rule.waitForIdle()

        assertEquals(listOf("movement m-1", "close amount", "close amount"), clicks)
    }

    @Test
    fun unaListaQueSeQuedaSinMovimientosLoDice() {
        show(amountList = ReportAmountList(null, money(0), emptyList()))

        node("reports_amount_empty").assertIsDisplayed()
    }

    @Test
    fun cadaMesDelGraficoSeLeeComoTexto_yLoQueFaltaSeSenala() {
        show()

        scrollTo("reports_trend")
        scrollTo("reports_trend_retry")
        node("reports_trend_month_$dec").performScrollTo()
            .assert(hasContentDescription("${formatMonth(dec)}, ${money(5_500).formatted()}, Parcial"))
        node("reports_trend_month_$nov")
            .assert(hasContentDescription("${formatMonth(nov)}, ${money(3_000).formatted()}"))
        node("reports_trend_month_2026-10")
            .assert(hasContentDescription("${formatMonth(YearMonth.of(2026, 10))}, Sin datos"))
        node("reports_trend_retry").performClick()
        node("reports_trend_range_TWELVE").performScrollTo().performClick()

        assertEquals(listOf("retry", "range TWELVE"), clicks)
    }

    @Test
    fun unMesDelGraficoDescargandoNoSeDaPorPerdido() {
        show(content = content(trend = trend.copy(loadingMonths = setOf(YearMonth.of(2026, 10)))))

        scrollTo("reports_trend")
        node("reports_trend_missing").assertDoesNotExist()
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assert(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        assertExists().also { check(matcher.matches(fetchSemanticsNode())) { "No cumple: ${matcher.description}" } }
}
