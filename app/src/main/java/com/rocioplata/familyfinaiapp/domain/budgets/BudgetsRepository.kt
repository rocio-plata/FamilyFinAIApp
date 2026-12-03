package com.rocioplata.familyfinaiapp.domain.budgets

import com.rocioplata.familyfinaiapp.domain.money.Money
import kotlinx.coroutines.flow.Flow
import java.time.YearMonth

/** Límites de los presupuestos; lo gastado no sale de aquí sino de los movimientos (RF-10). */
interface BudgetsRepository {
    /** Datos vigentes del mes: caché válida y, tras cada refresco o cambio correcto, los del backend. */
    fun budgets(familyId: String, month: YearMonth): Flow<BudgetsData>

    /** Descarga los presupuestos del mes; nunca lanza por fallos de red o de servidor. */
    suspend fun refresh(familyId: String, month: YearMonth): BudgetResult<Unit>

    suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget>

    /** Cambia el monto de [budget]; solo afecta a su mes (RF-03). */
    suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget>

    /** Quita [budget] de su mes (RF-05). */
    suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit>

    /** Copia a [month], que debe estar vacío, los presupuestos del mes anterior (RF-04). */
    suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy>

    /** Borra los datos guardados y en memoria al terminar la sesión; no espera a la red. */
    suspend fun clear()

    /**
     * Olvida lo guardado y en memoria de las familias que no estén en [familyIds] y no guarda nada más de ellas hasta
     * que vuelvan a estarlo; las demás no se tocan. No espera a la red.
     */
    suspend fun retainFamilies(familyIds: Set<String>)
}
