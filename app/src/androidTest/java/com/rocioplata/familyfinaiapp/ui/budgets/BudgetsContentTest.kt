package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetOverview
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetRow
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetStatus
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetSummary
import com.rocioplata.familyfinaiapp.domain.budgets.UnbudgetedCategory
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.After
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
        canEdit: Boolean = true,
        available: List<BudgetCategoryOption> = listOf(freeOption),
        canCopy: Boolean = false,
    ) = BudgetsContentState.Content(
        overview, isStale, isRefreshing, hasCategories, canEdit, canCopyPrevious = canCopy,
        availableCategories = available,
    )

    private val freeOption get() = BudgetCategoryOption(category("c-9", "Regalos"), 3)

    private fun createForm(change: BudgetFormState.() -> BudgetFormState = { this }) = BudgetFormUiState(
        BudgetFormState(BudgetFormTarget.Create, month, "CLP", null, "", "").change(),
        selected = null,
        options = listOf(freeOption),
    )

    private fun changeForm(change: BudgetFormState.() -> BudgetFormState = { this }) = BudgetFormUiState(
        BudgetFormState(BudgetFormTarget.Change(rows[0].budget), month, "CLP", "c-1", "100000", "100000").change(),
        selected = BudgetCategoryOption(rows[0].category, 0),
        options = emptyList(),
    )

    private val empty = BudgetOverview(emptyList(), emptyList(), BudgetSummary(money(0), money(0), money(0)))

    private fun show(
        content: BudgetsContentState = content(),
        isPast: Boolean = false,
        canGoNext: Boolean = true,
        isCurrentMonth: Boolean = true,
        form: BudgetFormUiState? = null,
        notice: BudgetsNotice? = null,
        isCopying: Boolean = false,
    ) {
        rule.setContent {
            FamilyFinAIAppTheme {
                BudgetsContent(
                    state = BudgetsUiState(month, canGoNext, isCurrentMonth, isPast, content, form, notice, isCopying),
                    onPreviousMonth = { clicks += "previous" },
                    onNextMonth = { clicks += "next" },
                    onCurrentMonth = { clicks += "current" },
                    onRetry = { clicks += "retry" },
                    onCreate = { clicks += "create" },
                    onChange = { clicks += "change ${it.id}" },
                    formActions = BudgetFormActions(
                        onCategorySelected = { clicks += "category $it" },
                        onAmountChange = { clicks += "amount $it" },
                        onSave = { clicks += "save" },
                        onCloseRequest = { clicks += "close" },
                        onConfirmDiscard = { clicks += "discard" },
                        onDismissDiscard = { clicks += "keep" },
                        onRequestRemoval = { clicks += "remove" },
                        onConfirmRemoval = { clicks += "remove confirmed" },
                        onDismissRemoval = { clicks += "remove cancelled" },
                    ),
                    onNoticeShown = { clicks += "notice shown" },
                    onCopyPrevious = { clicks += "copy" },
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
        // El callback llega tras la salida de la transición (020, RF-08).
        rule.waitForIdle()

        assertEquals(listOf("previous", "current"), clicks)
    }

    // --- Cambiar de mes deslizando (020) ---

    private fun swipeList(fromX: Float, toX: Float) {
        rule.onNodeWithTag("budgets_screen").performTouchInput {
            val y = 160.dp.toPx()
            swipe(Offset(width * fromX, y), Offset(width * toX, y), 200)
        }
        rule.waitForIdle()
    }

    @Test
    fun deslizar_cambiaDeMesEnAmbosSentidos() {
        show(canGoNext = true)

        swipeList(0.1f, 0.9f)
        swipeList(0.9f, 0.1f)

        assertEquals(listOf("previous", "next"), clicks)
    }

    @Test
    fun deslizar_enElUltimoMesPermitidoNoAvanza() {
        show(canGoNext = false, isCurrentMonth = false)

        swipeList(0.9f, 0.1f)

        assertEquals(emptyList<String>(), clicks)
    }

    @Test
    fun deslizar_conElFormularioAbiertoNoCambiaDeMes() {
        show(form = createForm())

        rule.onNodeWithTag("budget_form").performTouchInput {
            swipe(Offset(width * 0.9f, centerY), Offset(width * 0.1f, centerY), 200)
        }
        rule.onNodeWithTag("budget_form").performTouchInput {
            swipe(Offset(width * 0.1f, centerY), Offset(width * 0.9f, centerY), 200)
        }
        rule.waitForIdle()

        assertEquals(emptyList<String>(), clicks.filter { it == "previous" || it == "next" })
    }

    private var openedKeyboard = false

    // Solo si el test lo abrió: sin una ventana con foco, Espresso falla al intentar cerrarlo.
    @After
    fun hideKeyboard() {
        if (openedKeyboard) closeSoftKeyboard()
    }

    @Test
    fun mesEditable_ofreceNuevoPresupuestoYCambiarAlTocarUnaFila() {
        show()

        scrollTo("budget_c-1")
        rule.onNodeWithTag("budget_c-1").assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        scrollTo("budgets_new")
        rule.onNodeWithTag("budgets_new").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf("change b-c-1", "create"), clicks)
    }

    @Test
    fun mesDeSoloConsulta_noOfreceCambios() {
        show(content(canEdit = false), isPast = true)

        scrollTo("budget_c-1")
        rule.onNodeWithTag("budget_c-1").assertHasNoClickAction()
        scrollTo("budgets_unbudgeted_c-9")
        rule.onNodeWithTag("budgets_new").assertDoesNotExist()
        rule.onNodeWithTag("budgets_all_budgeted").assertDoesNotExist()
    }

    @Test
    fun sinCategoriasDisponibles_seDiceElMotivo() {
        show(content(available = emptyList()))

        scrollTo("budgets_all_budgeted")
        rule.onNodeWithTag("budgets_all_budgeted").assertIsDisplayed()
        rule.onNodeWithTag("budgets_new").assertDoesNotExist()
    }

    @Test
    fun sinCategoriasActivas_seDiceElMotivo() {
        show(content(hasCategories = false, available = emptyList()))

        scrollTo("budgets_no_categories")
        rule.onNodeWithText("No hay categorías de gasto activas a las que poner un presupuesto.").assertIsDisplayed()
        rule.onNodeWithTag("budgets_new").assertDoesNotExist()
    }

    @Test
    fun alta_eligeCategoriaYEscribeElMonto() {
        show(form = createForm())

        rule.onNodeWithTag("budget_form_category").performClick()
        rule.onNodeWithTag("budget_form_option_c-9").performClick()
        openedKeyboard = true
        rule.onNodeWithTag("budget_form_amount").performTextInput("5")
        rule.onNodeWithTag("budget_form_save").performClick()
        rule.onNodeWithTag("budget_form_cancel").performClick()

        assertEquals(listOf("category c-9", "amount 5", "save", "close"), clicks)
        rule.onNodeWithTag("budget_form_remove").assertDoesNotExist()
    }

    @Test
    fun alta_muestraLosErroresDeLosCamposYDelEnvio() {
        show(
            form = createForm {
                copy(categoryMissing = true, amountError = AmountError.REQUIRED, failure = BudgetFailure.Offline)
            },
        )

        rule.onNodeWithText("Elige una categoría.").assertIsDisplayed()
        rule.onNodeWithText("Escribe el monto.").assertIsDisplayed()
        rule.onNodeWithTag("budget_form_failure").assertTextContains("No hay conexión", substring = true)
    }

    @Test
    fun cambio_muestraCategoriaYMontoYPermiteQuitar() {
        show(form = changeForm())

        rule.onNodeWithTag("budget_form_category_name").assertTextEquals("Alimentación")
        rule.onNodeWithTag("budget_form_amount").assertTextContains("100000")
        rule.onNodeWithTag("budget_form_category").assertDoesNotExist()
        rule.onNodeWithTag("budget_form_remove").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf("remove"), clicks)
    }

    @Test
    fun guardando_deshabilitaElDialogoYMuestraElProgreso() {
        show(form = changeForm { copy(isSaving = true) })

        rule.onNodeWithTag("budget_form_save").assertIsNotEnabled()
        rule.onNodeWithTag("budget_form_cancel").assertIsNotEnabled()
        rule.onNodeWithTag("budget_form_remove").assertIsNotEnabled()
        rule.onNodeWithTag("budget_form_amount").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Guardando", useUnmergedTree = true).assertExists()
    }

    @Test
    fun quitar_pideConfirmacion() {
        show(form = changeForm { copy(confirmingRemoval = true) })

        rule.onNodeWithText("¿Quitar este presupuesto?").assertIsDisplayed()
        rule.onNodeWithTag("budget_remove_keep").performClick()
        rule.onNodeWithTag("budget_remove_confirm").performClick()

        assertEquals(listOf("remove cancelled", "remove confirmed"), clicks)
    }

    @Test
    fun descartar_pideConfirmacion() {
        show(form = changeForm { copy(confirmingDiscard = true) })

        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithTag("budget_discard_keep").performClick()
        rule.onNodeWithTag("budget_discard_confirm").performClick()

        assertEquals(listOf("keep", "discard"), clicks)
    }

    @Test
    fun atras_pideCerrarElDialogo() {
        show(form = changeForm())
        // Atrás va a la ventana con foco: primero tiene que estar la del diálogo.
        openedKeyboard = true
        rule.onNodeWithTag("budget_form_amount").performClick()
        closeSoftKeyboard()

        pressBack()
        rule.waitForIdle()

        assertEquals(listOf("close"), clicks)
    }

    @Test
    fun elAvisoSeMuestraYSeConsume() {
        show(notice = BudgetsNotice.MonthIsPast)

        rule.onNodeWithText("Ese mes ya pasó: sus presupuestos solo se pueden consultar.").assertIsDisplayed()
        assertEquals(listOf("notice shown"), clicks)
    }

    @Test
    fun mesVacioConAnterior_ofreceCopiarYNuevoPresupuesto() {
        show(content(empty, canCopy = true))

        scrollTo("budgets_copy_previous")
        rule.onNodeWithTag("budgets_copy_previous").assertIsEnabled().assertHeightIsAtLeast(48.dp).performClick()
        scrollTo("budgets_new")
        rule.onNodeWithTag("budgets_new").assertIsDisplayed()

        assertEquals(listOf("copy"), clicks)
    }

    @Test
    fun sinAnteriorOConPresupuestos_noOfreceCopiar() {
        show()

        scrollTo("budgets_new")
        rule.onNodeWithTag("budgets_copy_previous").assertDoesNotExist()
    }

    @Test
    fun copiando_deshabilitaLasAccionesYMuestraElProgreso() {
        show(content(empty, canCopy = true), isCopying = true)

        scrollTo("budgets_copy_previous")
        rule.onNodeWithTag("budgets_copy_previous").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Copiando", useUnmergedTree = true).assertExists()
        scrollTo("budgets_new")
        rule.onNodeWithTag("budgets_new").assertIsNotEnabled()
    }

    @Test
    fun avisoDeOmitidas_diceCuantas() {
        show(notice = BudgetsNotice.CopiedWithOmissions(copied = 2, omitted = 3))

        rule.onNodeWithText("3 de categorías archivadas no se copiaron", substring = true).assertIsDisplayed()
    }

    @Test
    fun avisoDeOmitidas_siNoSeCopioNada() {
        show(notice = BudgetsNotice.CopiedWithOmissions(copied = 0, omitted = 1))

        rule.onNodeWithText("No se copió nada", substring = true).assertIsDisplayed()
    }

    @Test
    fun avisoDeOtraMonedaAlCopiar() {
        show(notice = BudgetsNotice.CopyCurrencyMismatch)

        rule.onNodeWithText("No se puede copiar: el mes anterior usa otra moneda.").assertIsDisplayed()
    }
}
