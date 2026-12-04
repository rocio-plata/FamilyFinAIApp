package com.rocioplata.familyfinaiapp.domain.budgets

import java.time.YearMonth

/**
 * Qué meses se pueden consultar y cambiar (RF-08, RF-11). [current] es el mes en curso según el dispositivo. El
 * backend no impone estas reglas, así que se comprueban al mostrar y al guardar.
 */
object BudgetMonths {
    /** Cuántos meses después del actual se pueden preparar. */
    const val MONTHS_AHEAD = 12L

    /** Los meses pasados son de solo consulta; también los que quedan más allá del límite. */
    fun isEditable(month: YearMonth, current: YearMonth): Boolean =
        !month.isBefore(current) && !month.isAfter(current.plusMonths(MONTHS_AHEAD))

    /** Hacia atrás no hay límite; hacia delante, hasta [MONTHS_AHEAD] meses. */
    fun canGoNext(month: YearMonth, current: YearMonth): Boolean = month.isBefore(current.plusMonths(MONTHS_AHEAD))
}
