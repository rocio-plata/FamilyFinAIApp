package com.rocioplata.familyfinaiapp.ui.proposals

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.proposals.BudgetPlanItem
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.YearMonth

/** «Revisar y crear» de los presupuestos propuestos (T-11 de la 019: RF-10, CA-04, CA-14, CA-15). */
@RunWith(AndroidJUnit4::class)
class BudgetProposalContentTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val month = YearMonth.now()
    private fun category(id: String, name: String) = Category(id, CategoryType.EXPENSE, name, null, CategoryStatus.ACTIVE, emptyList())
    private val plan = Proposal.BudgetPlan(
        key = "budgets|$month", month = month,
        items = listOf(
            BudgetPlanItem(category("c-food", "Comida"), Money(320_000, "CLP")),
            BudgetPlanItem(category("c-home", "Hogar"), Money(150_000, "CLP")),
            BudgetPlanItem(category("c-fun", "Ocio"), Money(40_000, "CLP")),
        ),
    )

    private class FakeBudgets : BudgetsRepository {
        val data = MutableStateFlow(BudgetsData(emptyList()))
        val created = mutableListOf<NewBudget>()
        val failures = mutableMapOf<String, BudgetFailure>()

        override fun budgets(familyId: String, month: YearMonth): Flow<BudgetsData> = data
        override suspend fun refresh(familyId: String, month: YearMonth): BudgetResult<Unit> = BudgetResult.Success(Unit)
        override suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> {
            created += budget
            failures[budget.categoryId]?.let { return BudgetResult.Failure(it) }
            return BudgetResult.Success(Budget("b-${budget.categoryId}", budget.categoryId, budget.month, budget.limit))
        }
        override suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget> = error("No se usa")
        override suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit> = error("No se usa")
        override suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> = error("No se usa")
        override suspend fun clear() = Unit
        override suspend fun retainFamilies(familyIds: Set<String>) = Unit
    }

    private val budgets = FakeBudgets()
    private val done = mutableListOf<Pair<Int, Int>>()
    private var closed = 0
    private lateinit var viewModel: BudgetProposalViewModel

    // Como en `AssistantChatLifecycleTest`: tras recrear la actividad, Espresso no encuentra la raíz con foco.
    @After
    fun closeKeyboard() {
        rule.activityRule.scenario.onActivity {
            WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime())
        }
    }

    private fun show() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            viewModel = BudgetProposalViewModel(
                budgets, "f-1", plan, "CLP", MovementDates(),
                onDone = { c, s -> done += c to s },
                onClose = { closed++ },
            )
        }
        setContent()
    }

    // El ViewModel vive fuera de la composición, como en la app: sobrevive a recrear la actividad.
    private fun setContent() = rule.setContent {
        FamilyFinAIAppTheme {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            BudgetProposalContent(
                state,
                BudgetProposalActions(
                    onBack = viewModel::requestClose,
                    onCheckedChange = viewModel::onCheckedChange,
                    onAmountChange = viewModel::onAmountChange,
                    onCreate = viewModel::create,
                    onConfirmDiscard = viewModel::confirmDiscard,
                    onDismissDiscard = viewModel::dismissDiscard,
                    onNoticeConsumed = viewModel::consumeNotice,
                ),
            )
        }
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)
    private fun scrollTo(value: String) = rule.onNodeWithTag("proposal_budgets_list").performScrollToNode(hasTestTag(value))

    @Test
    fun filasConCasillaYMontoEtiquetado_yBotonConCuantas() {
        show()

        rule.onNodeWithText("Límites según lo que gastaron", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("proposal_budget_check_c-food").assertIsOn().assertTextContains("Comida")
        // El campo se lee con el nombre de su categoría.
        rule.onNodeWithTag("proposal_budget_amount_c-food").assertTextContains("Límite de «Comida»", substring = true)
        rule.onNodeWithTag("proposal_budget_amount_c-food").assertTextContains("320000", substring = true)
        rule.onNodeWithTag("proposal_budgets_create").assertTextContains("Crear 3 presupuestos").assertIsEnabled()

        rule.onNodeWithTag("proposal_budget_check_c-food").performClick()
        rule.onNodeWithTag("proposal_budget_check_c-food").assertIsOff()
        rule.onNodeWithTag("proposal_budget_amount_c-food").assertIsNotEnabled()
        rule.onNodeWithTag("proposal_budgets_create").assertTextContains("Crear 2 presupuestos")
    }

    @Test
    fun crear_editaYDesmarca_ySoloEnviaLasMarcadas() {
        show()

        rule.onNodeWithTag("proposal_budget_amount_c-food").performTextReplacement("300000")
        scrollTo("proposal_budget_check_c-fun")
        rule.onNodeWithTag("proposal_budget_check_c-fun").performClick()
        Espresso.closeSoftKeyboard()
        rule.onNodeWithTag("proposal_budgets_create").performClick()
        rule.waitForIdle()

        assertEquals(
            listOf(NewBudget("c-food", month, Money(300_000, "CLP")), NewBudget("c-home", month, Money(150_000, "CLP"))),
            budgets.created,
        )
        assertEquals(listOf(2 to 0), done)
    }

    @Test
    fun resultadoPorFila_yReintentarSoloLoQueFalta() {
        budgets.failures["c-food"] = BudgetFailure.Duplicate
        budgets.failures["c-home"] = BudgetFailure.Network
        show()

        rule.onNodeWithTag("proposal_budgets_create").performClick()
        rule.waitForIdle()

        tag("proposal_budget_status_c-food").assertTextContains("Ya tenía presupuesto: se omitió")
        tag("proposal_budget_status_c-home").assertTextContains("No se creó.", substring = true)
        // El resultado se anuncia (CA-15).
        tag("proposal_budget_status_c-home").assert(
            SemanticsMatcher("liveRegion") { it.config.getOrNull(SemanticsProperties.LiveRegion) != null },
        )
        scrollTo("proposal_budget_status_c-fun")
        tag("proposal_budget_status_c-fun").assertTextContains("Creado")
        rule.onNodeWithTag("proposal_budgets_create").assertTextContains("Reintentar 1 presupuesto")
        rule.onNodeWithTag("proposal_budget_check_c-food").assertIsNotEnabled()

        budgets.failures.remove("c-home")
        budgets.created.clear()
        rule.onNodeWithTag("proposal_budgets_create").performClick()
        rule.waitForIdle()

        assertEquals(listOf("c-home"), budgets.created.map { it.categoryId })
        assertEquals(listOf(2 to 1), done)
    }

    @Test
    fun categoriaQueYaTienePresupuesto_seIndicaYNoSeMarca() {
        budgets.data.value = BudgetsData(listOf(Budget("b-x", "c-home", month, Money(99_000, "CLP"))))
        show()

        tag("proposal_budget_status_c-home").assertTextContains("Ya tiene presupuesto este mes")
        rule.onNodeWithTag("proposal_budget_check_c-home").assertIsOff().assertIsNotEnabled()
        rule.onNodeWithTag("proposal_budget_check_c-home").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off),
        )
        rule.onNodeWithTag("proposal_budgets_create").assertTextContains("Crear 2 presupuestos")
    }

    @Test
    fun alRecrearLaActividad_seConservaLoEditado() {
        show()
        rule.onNodeWithTag("proposal_budget_amount_c-food").performTextReplacement("280000")
        Espresso.closeSoftKeyboard()
        rule.onNodeWithTag("proposal_budget_check_c-home").performClick()

        rule.activityRule.scenario.recreate()
        setContent()

        rule.onNodeWithTag("proposal_budget_amount_c-food").assertTextContains("280000", substring = true)
        rule.onNodeWithTag("proposal_budget_check_c-home").assertIsOff()
        rule.onNodeWithTag("proposal_budgets_create").assertTextContains("Crear 2 presupuestos")
    }

    @Test
    fun atrasConCambios_pideConfirmar_ySinCambiosCierra() {
        show()
        rule.onNodeWithTag("proposal_budget_check_c-home").performClick()

        Espresso.pressBack()
        rule.onNodeWithTag("proposal_discard_dismiss").assertIsDisplayed().performClick()
        assertEquals(0, closed)

        rule.onNodeWithTag("proposal_back").performClick()
        rule.onNodeWithTag("proposal_discard_confirm").performClick()
        rule.waitForIdle()
        assertEquals(1, closed)
        assertEquals(emptyList<NewBudget>(), budgets.created)
    }

    @Test
    fun atrasSinCambios_cierraSinPreguntar() {
        show()

        rule.onNodeWithTag("proposal_back").performClick()
        rule.waitForIdle()

        rule.onNodeWithTag("proposal_discard_confirm").assertDoesNotExist()
        assertEquals(1, closed)
    }

    @Test
    fun sinConexion_muestraElAviso_yNoCambiaNada() {
        budgets.failures["c-food"] = BudgetFailure.Offline
        show()

        rule.onNodeWithTag("proposal_budgets_create").performClick()

        rule.onNodeWithText("No hay conexión", substring = true).assertIsDisplayed()
        rule.onNodeWithTag("proposal_budgets_create").assertTextContains("Crear 3 presupuestos")
        assertEquals(emptyList<Pair<Int, Int>>(), done)
    }
}
