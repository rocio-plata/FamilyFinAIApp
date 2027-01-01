package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.espresso.Espresso.closeSoftKeyboard
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryResult
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.ColorUpdate
import com.rocioplata.familyfinaiapp.domain.categories.IconUpdate
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.ChangeMark
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementChanges
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Los diálogos de «Presupuestos» con el ViewModel real y repositorios falsos (T-14, CA-02, CA-05). */
class BudgetsFormsTest {
    @get:Rule
    val rule = createComposeRule()

    private val month = YearMonth.of(2026, 12)
    private val budgets = FakeBudgets(month)

    @After
    fun hideKeyboard() = closeSoftKeyboard()

    private fun restorable(): StateRestorationTester {
        val viewModel = BudgetsViewModel(
            budgets, EmptyMovements, TwoCategories, "f-1", "CLP",
            MovementDates(Clock.fixed(Instant.parse("2026-12-16T12:00:00Z"), ZoneId.of("UTC"))),
            object : ConnectivityObserver {
                override val isOnline: Flow<Boolean> = flowOf(true)
            },
        )
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            FamilyFinAIAppTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                BudgetsContent(
                    state = state,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onCurrentMonth = viewModel::goToCurrentMonth,
                    onCreate = viewModel::openCreate,
                    onChange = viewModel::openChange,
                    formActions = viewModel.formActions(),
                    onNoticeShown = viewModel::consumeNotice,
                )
            }
        }
        return restoration
    }

    @Test
    fun alta_conservaCategoriaYMontoAlRecrearYGuarda() {
        val restoration = restorable()
        rule.onNodeWithTag("budgets_new").performClick()
        rule.onNodeWithTag("budget_form_category").performClick()
        rule.onNodeWithTag("budget_form_option_c-fun").performClick()
        rule.onNodeWithTag("budget_form_amount").performTextInput("50000")

        restoration.emulateSavedInstanceStateRestore()

        rule.onNodeWithTag("budget_form_category").assertTextContains("Ocio")
        rule.onNodeWithTag("budget_form_amount").assertTextContains("50000")
        rule.onNodeWithTag("budget_form_save").performClick()
        rule.onNodeWithTag("budget_form").assertDoesNotExist()
        assertEquals(Money(50_000, "CLP"), budgets.current().single { it.categoryId == "c-fun" }.limit)
    }

    @Test
    fun descarte_laConfirmacionSobreviveARecrear() {
        val restoration = restorable()
        rule.onNodeWithTag("budget_c-food").performClick()
        rule.onNodeWithTag("budget_form_amount").performTextReplacement("1")
        rule.onNodeWithTag("budget_form_cancel").performClick()

        restoration.emulateSavedInstanceStateRestore()

        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithTag("budget_discard_confirm").performClick()
        rule.onNodeWithTag("budget_form").assertDoesNotExist()
        assertEquals(Money(200_000, "CLP"), budgets.current().single().limit)
    }

    @Test
    fun quitar_laConfirmacionSobreviveARecrearYElPresupuestoDesaparece() {
        val restoration = restorable()
        rule.onNodeWithTag("budget_c-food").performClick()
        rule.onNodeWithTag("budget_form_remove").performClick()

        restoration.emulateSavedInstanceStateRestore()

        rule.onNodeWithText("¿Quitar este presupuesto?").assertIsDisplayed()
        rule.onNodeWithTag("budget_remove_confirm").performClick()
        rule.onNodeWithTag("budget_c-food").assertDoesNotExist()
        rule.onNodeWithTag("budgets_empty").assertIsDisplayed()
    }

    private class FakeBudgets(private val month: YearMonth) : BudgetsRepository {
        private val data = MutableStateFlow(
            BudgetsData(listOf(Budget("b-1", "c-food", month, Money(200_000, "CLP")))),
        )

        fun current(): List<Budget> = data.value.budgets.orEmpty()

        override fun budgets(familyId: String, month: YearMonth): Flow<BudgetsData> =
            if (month == this.month) data else flowOf(BudgetsData(emptyList()))

        override suspend fun refresh(familyId: String, month: YearMonth): BudgetResult<Unit> = BudgetResult.Success(Unit)

        override suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> {
            val created = Budget("b-2", budget.categoryId, budget.month, budget.limit)
            data.value = BudgetsData(current() + created)
            return BudgetResult.Success(created)
        }

        override suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget> =
            error("No se usa")

        override suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit> {
            data.value = BudgetsData(current() - budget)
            return BudgetResult.Success(Unit)
        }

        override suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> =
            error("No se usa")
        override suspend fun clear() = Unit
        override suspend fun retainFamilies(familyIds: Set<String>) = Unit
    }

    private object EmptyMovements : MovementsRepository {
        override fun movements(familyId: String, month: YearMonth) = flowOf(MovementsData(emptyList()))
        override fun movement(familyId: String, movementId: String) = flowOf(null)
        override suspend fun refresh(familyId: String, month: YearMonth) = MovementResult.Success(Unit)
        override suspend fun createMovement(familyId: String, movement: NewMovement) = error("No se usa")
        override suspend fun recordCreated(familyId: String, movement: Movement) = error("No se usa")
        override suspend fun editMovement(familyId: String, movementId: String, changes: MovementChanges) =
            error("No se usa")
        override suspend fun deleteMovement(familyId: String, movementId: String) = error("No se usa")
        override suspend fun changeMark() = error("No se usa")
        override suspend fun applyExternal(movementsByFamily: Map<String, Movement>, mark: ChangeMark) = error("No se usa")
        override suspend fun markCounterpartDeleted(familyId: String, mark: ChangeMark) = error("No se usa")
        override suspend fun removeTransfer(transferId: String, mark: ChangeMark) = error("No se usa")
        override suspend fun lastUsedPaymentMethodId(familyId: String): String? = null
        override suspend fun clear() = Unit
        override suspend fun retainFamilies(familyIds: Set<String>) = Unit
    }

    private object TwoCategories : CategoriesRepository {
        private fun category(id: String, name: String) =
            Category(id, CategoryType.EXPENSE, name, null, CategoryStatus.ACTIVE, emptyList())

        override fun categories(familyId: String) =
            flowOf(CategoriesData(listOf(category("c-food", "Comida"), category("c-fun", "Ocio"))))

        override suspend fun refresh(familyId: String) = CategoryResult.Success(Unit)
        override suspend fun createCategory(familyId: String, type: CategoryType, name: String, icon: String?, color: String?) =
            error("No se usa")
        override suspend fun updateCategory(familyId: String, categoryId: String, newName: String?, icon: IconUpdate, color: ColorUpdate) =
            error("No se usa")
        override suspend fun deprecateCategory(familyId: String, categoryId: String) = error("No se usa")
        override suspend fun deleteCategory(familyId: String, categoryId: String) = error("No se usa")
        override suspend fun reactivateCategory(familyId: String, categoryId: String) = error("No se usa")
        override suspend fun reorderCategories(familyId: String, type: CategoryType, activeCategoryIdsInOrder: List<String>) =
            error("No se usa")
        override suspend fun addTag(familyId: String, categoryId: String, name: String) = error("No se usa")
        override suspend fun renameTag(familyId: String, categoryId: String, tagId: String, name: String) =
            error("No se usa")
        override suspend fun reorderTags(familyId: String, categoryId: String, activeTagIdsInOrder: List<String>) =
            error("No se usa")
        override suspend fun deprecateTag(familyId: String, categoryId: String, tagId: String) = error("No se usa")
        override suspend fun deleteTag(familyId: String, categoryId: String, tagId: String) = error("No se usa")
        override suspend fun reactivateTag(familyId: String, categoryId: String, tagId: String) = error("No se usa")
        override suspend fun clear() = Unit
        override suspend fun retainFamilies(familyIds: Set<String>) = Unit
    }
}
