package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetOverview
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetRow
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetStatus
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetSummary
import com.rocioplata.familyfinaiapp.domain.budgets.UnbudgetedCategory
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth

class BudgetsContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val month = YearMonth.of(2026, 12)
    private val clicks = mutableListOf<String>()

    private fun money(amount: Long) = Money(amount, "CLP")

    private fun category(id: String, name: String, status: CategoryStatus = CategoryStatus.ACTIVE) =
        Category(id, CategoryType.EXPENSE, name, null, status, emptyList())

    private fun row(id: String, name: String, spent: Long, status: BudgetStatus, archived: Boolean = false) = BudgetRow(
        Budget("b-$id", id, month, money(100_000)),
        category(id, name, if (archived) CategoryStatus.DEPRECATED else CategoryStatus.ACTIVE),
        money(spent),
        0,
        status,
    )

    private val rows = listOf(
        row("c-1", "Alimentación", 79_000, BudgetStatus.WITHIN),
        row("c-2", "Transporte", 80_000, BudgetStatus.NEAR),
        row("c-3", "Salud", 120_000, BudgetStatus.EXCEEDED, archived = true),
    )

    private val overview = BudgetOverview(
        rows,
        listOf(UnbudgetedCategory(category("c-9", "Regalos"), money(15_000), 3)),
        BudgetSummary(money(300_000), money(279_000), money(15_000)),
    )

    private fun content(
        overview: BudgetOverview = this.overview,
        isStale: Boolean = false,
        isRefreshing: Boolean = false,
        hasCategories: Boolean = true,
    ) = BudgetsContentState.Content(overview, isStale, isRefreshing, hasCategories, canEdit = true, canCopyPrevious = false)

    private val empty = BudgetOverview(emptyList(), emptyList(), BudgetSummary(money(0), money(0), money(0)))

    private fun show(
        content: BudgetsContentState = content(),
        isPast: Boolean = false,
        canGoNext: Boolean = true,
        isCurrentMonth: Boolean = true,
    ) {
        rule.setContent {
            FamilyFinAIAppTheme {
                BudgetsContent(
                    state = BudgetsUiState(month, canGoNext, isCurrentMonth, isPast, content),
                    onPreviousMonth = { clicks += "previous" },
                    onNextMonth = { clicks += "next" },
                    onCurrentMonth = { clicks += "current" },
                    onRetry = { clicks += "retry" },
                )
            }
        }
    }

    private fun scrollTo(tag: String) = rule.onNodeWithTag("budgets_screen").performScrollToNode(hasTestTag(tag))

    private fun assertRow(tag: String, vararg parts: String) {
        scrollTo(tag)
        val matcher = parts.map { hasContentDescription(it, substring = true) }.reduce { a, b -> a and b }
        rule.onNodeWithTag(tag).assert(matcher)
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assert(matcher: androidx.compose.ui.test.SemanticsMatcher) =
        assertExists().also { check(matcher.matches(fetchSemanticsNode())) { "No cumple: ${matcher.description}" } }

    @Test
    fun cadaPresupuestoSeAnunciaConCategoriaLimiteGastadoRestanteYEstado() {
        show()

        assertRow(
            "budget_c-1", "Alimentación", "límite ${money(100_000).formatted()}", "gastado ${money(79_000).formatted()}",
            "restante ${money(21_000).formatted()}", "Dentro del límite",
        )
        assertRow("budget_c-2", "Transporte", "Cerca del límite")
        assertRow("budget_c-3", "Salud", "archivada", "restante ${money(-20_000).formatted()}", "Excedido")
    }

    @Test
    fun elResumenMuestraLosCincoMontos() {
        show()

        listOf(
            "budgets_summary_budgeted" to 300_000L,
            "budgets_summary_spent" to 279_000L,
            "budgets_summary_remaining" to 21_000L,
            "budgets_summary_unbudgeted" to 15_000L,
            "budgets_summary_total" to 294_000L,
        ).forEach { (tag, amount) -> rule.onNodeWithTag(tag).assertTextContains(money(amount).formatted()) }
    }

    @Test
    fun sinPresupuestoListaLasCategoriasConGastoSinEstado() {
        show()

        assertRow("budgets_unbudgeted_c-9", "Regalos, sin presupuesto, gastado ${money(15_000).formatted()}")
        rule.onNodeWithTag("budgets_unbudgeted_title").assertExists()
    }

    @Test
    fun sinGastoSinPresupuesto_noHayBloque() {
        show(content(overview.copy(unbudgeted = emptyList())))

        rule.onNodeWithTag("budgets_unbudgeted_title").assertDoesNotExist()
    }

    @Test
    fun mesEditableVacio_explicaLaFuncion() {
        show(content(empty))

        rule.onNodeWithText("Con ellos fijas cuánto gastar", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("budgets_summary").assertExists()
    }

    @Test
    fun mesPasadoVacio_diceQueNoTuvo() {
        show(content(empty), isPast = true, isCurrentMonth = false)

        rule.onNodeWithText("Este mes no tuvo presupuestos.").assertIsDisplayed()
    }

    @Test
    fun sinCategoriasDeGasto_loIndica() {
        show(content(empty, hasCategories = false))

        rule.onNodeWithText("No hay categorías de gasto activas", substring = true).assertIsDisplayed()
    }

    @Test
    fun datosAntiguosYRefresco_seAvisan() {
        show(content(isStale = true, isRefreshing = true))

        rule.onNodeWithTag("budgets_stale").assertIsDisplayed()
        rule.onNodeWithTag("budgets_refreshing").assertExists()
    }

    @Test
    fun cargaYError_conservanElSelector_yElErrorReintenta() {
        show(BudgetsContentState.Error)

        rule.onNodeWithTag("budgets_month_label").assertIsDisplayed()
        rule.onNodeWithTag("budgets_retry").performClick()

        assertEquals(listOf("retry"), clicks)
    }

    @Test
    fun cargando() {
        show(BudgetsContentState.Loading)

        rule.onNodeWithTag("budgets_loading").assertIsDisplayed()
        rule.onNodeWithTag("budgets_month_label").assertIsDisplayed()
    }

    @Test
    fun selectorDeMes_avisaYRespetaLosLimites() {
        show(canGoNext = false, isCurrentMonth = false)

        rule.onNodeWithTag("budgets_next_month").assertIsNotEnabled()
        rule.onNodeWithTag("budgets_previous_month").assertIsEnabled().performClick()
        rule.onNodeWithTag("budgets_current_month").performClick()

        assertEquals(listOf("previous", "current"), clicks)
    }
}
