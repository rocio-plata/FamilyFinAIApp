package com.rocioplata.familyfinaiapp.domain.proposals

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import java.time.LocalDate
import java.time.YearMonth

/**
 * Una propuesta de la bandeja (019), calculada en la app. [key] la identifica de forma estable para recordar que se
 * descartó (RF-05): la misma situación da la misma clave y otra situación (otro mes, otro concepto) da otra.
 */
sealed interface Proposal {
    val key: String

    /**
     * Un gasto que se registró los 3 meses anteriores y este mes aún falta (RF-07). Los datos son los del último
     * registro, para abrir el alta con ellos (RF-08); [category] puede estar archivada (el formulario la deja vacía).
     */
    data class MissingRecurring(
        override val key: String,
        val title: String,
        val category: Category,
        val tagId: String?,
        val paymentMethodId: String?,
        val lastAmount: Money,
        /** Día del mes en que suele registrarse, con tope en la longitud del mes en curso. */
        val usualDay: Int,
    ) : Proposal

    /**
     * Una transferencia a otra familia de la persona que se registró los 3 meses anteriores y este mes aún falta (RF-18 de la
     * 021). Las dos partes de la última, [lastTransferId], se leen al registrarla (RF-20).
     */
    data class MissingTransfer(
        override val key: String,
        val title: String,
        val counterpartFamilyName: String,
        val lastTransferId: String,
        val lastAmount: Money,
        val lastDate: LocalDate,
        /** Como en [MissingRecurring]. */
        val usualDay: Int,
    ) : Proposal

    /** Presupuestos propuestos para un mes que no tiene ninguno (RF-09), en el orden de las categorías. */
    data class BudgetPlan(
        override val key: String,
        val month: YearMonth,
        val items: List<BudgetPlanItem>,
    ) : Proposal

    /**
     * Movimientos de un concepto que están fuera de su categoría habitual (RF-12). [movements] son los que se moverían,
     * del más reciente al más antiguo; [habitualCount] los que ya están en [target].
     */
    data class Recategorize(
        override val key: String,
        val title: String,
        val type: MovementType,
        val target: Category,
        val targetTagId: String?,
        val movements: List<Movement>,
        val habitualCount: Int,
    ) : Proposal
}

data class BudgetPlanItem(val category: Category, val limit: Money)

/** Datos para calcular las propuestas; el mes en curso es el de [today]. */
data class ProposalsInput(
    val today: LocalDate,
    val current: List<Movement>,
    /** Movimientos de los 3 meses completos anteriores: el primero es el mes anterior. */
    val previous: List<List<Movement>>,
    /** Presupuestos del mes en curso; nulo si no hay datos. */
    val currentBudgets: List<Budget>?,
    /** Presupuestos del mes siguiente; nulo si no hay datos. */
    val nextBudgets: List<Budget>?,
    /** Categorías de la familia, archivadas incluidas, en el orden de la gestión. */
    val categories: List<Category>,
    val familyCurrency: String?,
    /** Propuestas descartadas (RF-05). */
    val dismissed: DismissedProposals = DismissedProposals.NONE,
) {
    init {
        require(previous.size == ProposalsCalculator.PREVIOUS_MONTHS) { "Se necesitan ${ProposalsCalculator.PREVIOUS_MONTHS} meses anteriores" }
    }
}
