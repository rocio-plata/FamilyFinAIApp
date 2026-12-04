package com.rocioplata.familyfinaiapp.domain.budgets

sealed interface BudgetFailure {
    /** No hay conexión; se devuelve sin llamar al backend. */
    data object Offline : BudgetFailure
    data object Network : BudgetFailure
    data object Unauthorized : BudgetFailure

    /** El backend rechazó la acción: ya no es miembro de la familia o su rol no lo permite. */
    data object NotAllowed : BudgetFailure

    /** La categoría ya tiene un presupuesto en ese mes. */
    data object Duplicate : BudgetFailure

    /** Se intentó copiar a un mes que ya tiene presupuestos. */
    data object PeriodNotEmpty : BudgetFailure

    /** El mes anterior al de destino no tiene presupuestos. */
    data object NothingToCopy : BudgetFailure

    /** El presupuesto ya no existe. */
    data object NotFound : BudgetFailure
    data object CategoryNotFound : BudgetFailure
    data object CategoryNotActive : BudgetFailure
    data object CategoryNotExpense : BudgetFailure

    /** El monto no está en la moneda de la familia o, al copiar, el mes anterior usa otra. */
    data object CurrencyMismatch : BudgetFailure
    data object InvalidData : BudgetFailure
    data object Unknown : BudgetFailure
}

/** Resultado de una operación: los fallos de red o de servidor nunca se lanzan. */
sealed interface BudgetResult<out T> {
    data class Success<out T>(val value: T) : BudgetResult<T>
    data class Failure(val failure: BudgetFailure) : BudgetResult<Nothing>
}
