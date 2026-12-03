package com.rocioplata.familyfinaiapp.domain.budgets

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth

class BudgetMonthsTest {
    private val current = YearMonth.of(2026, 12)

    @Test
    fun elMesPasadoNoSeEdita_peroSePuedeAvanzarDesdeEl() {
        val past = YearMonth.of(2026, 11)

        assertFalse(BudgetMonths.isEditable(past, current))
        assertTrue(BudgetMonths.canGoNext(past, current))
    }

    @Test
    fun elMesEnCursoSeEdita() {
        assertTrue(BudgetMonths.isEditable(current, current))
        assertTrue(BudgetMonths.canGoNext(current, current))
    }

    @Test
    fun docesMesesDespuesEsElUltimo_aunCambiandoDeAnio() {
        val last = YearMonth.of(2027, 12)

        assertTrue(BudgetMonths.isEditable(last, current))
        assertFalse(BudgetMonths.canGoNext(last, current))
        assertTrue(BudgetMonths.canGoNext(YearMonth.of(2027, 11), current))
    }

    @Test
    fun treceMesesDespuesNoSeEdita() {
        assertFalse(BudgetMonths.isEditable(YearMonth.of(2028, 1), current))
    }
}
