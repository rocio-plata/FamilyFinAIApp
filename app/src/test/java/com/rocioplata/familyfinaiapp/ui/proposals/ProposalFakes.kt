package com.rocioplata.familyfinaiapp.ui.proposals

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.proposals.DismissedProposals
import com.rocioplata.familyfinaiapp.domain.proposals.ProposalDismissalsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.YearMonth

/** Presupuestos en memoria para los tests de las propuestas (019). */
internal class FakeBudgets : BudgetsRepository {
    val data = mutableMapOf<YearMonth, MutableStateFlow<BudgetsData>>()
    val refreshed = mutableListOf<YearMonth>()
    val created = mutableListOf<NewBudget>()
    var createGate: CompletableDeferred<Unit>? = null

    /** Resultado de cada alta según su categoría; sin entrada, éxito. */
    var createFailures: MutableMap<String, BudgetFailure> = mutableMapOf()

    fun flowOf(month: YearMonth) = data.getOrPut(month) { MutableStateFlow(BudgetsData()) }

    override fun budgets(familyId: String, month: YearMonth): Flow<BudgetsData> = flowOf(month)

    override suspend fun refresh(familyId: String, month: YearMonth): BudgetResult<Unit> {
        refreshed += month
        return BudgetResult.Success(Unit)
    }

    override suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> {
        created += budget
        createGate?.await()
        createFailures[budget.categoryId]?.let { return BudgetResult.Failure(it) }
        return BudgetResult.Success(Budget("b-${budget.categoryId}", budget.categoryId, budget.month, budget.limit))
    }

    override suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget> = error("No se usa")
    override suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit> = error("No se usa")
    override suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> = error("No se usa")
    override suspend fun clear() = Unit
    override suspend fun retainFamilies(familyIds: Set<String>) = Unit
}

/** Descartes en memoria, con las claves en claro para poder comprobarlas. */
internal class FakeDismissals : ProposalDismissalsRepository {
    val keys = MutableStateFlow(emptySet<String>())

    override fun dismissed(familyId: String): Flow<DismissedProposals> = keys.map { DismissedProposals.of(it) }

    override suspend fun dismiss(familyId: String, key: String) {
        keys.value = keys.value + key
    }

    override suspend fun clear() {
        keys.value = emptySet()
    }

    override suspend fun retainFamilies(familyIds: Set<String>) = Unit
}
