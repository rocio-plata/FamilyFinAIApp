package com.rocioplata.familyfinaiapp.ui.common

import com.rocioplata.familyfinaiapp.ui.common.MonthChangeDirection.Next
import com.rocioplata.familyfinaiapp.ui.common.MonthChangeDirection.Previous
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthSwipeTest {
    private val density = 2.5f

    private fun direction(
        dxDp: Float,
        velocityDp: Float = 0f,
        isRtl: Boolean = false,
        canGoPrevious: Boolean = true,
        canGoNext: Boolean = true,
    ) = monthSwipeDirection(dxDp * density, velocityDp * density, density, isRtl, canGoPrevious, canGoNext)

    @Test
    fun haciaLaIzquierdaEsElMesSiguienteYHaciaLaDerechaElAnterior() {
        assertEquals(Next, direction(-64f))
        assertEquals(Previous, direction(64f))
    }

    @Test
    fun unGestoLentoPorDebajoDel64DpNoCambiaDeMes() {
        assertNull(direction(-63.9f))
        assertNull(direction(63.9f, velocityDp = 999f))
    }

    @Test
    fun unGestoRapidoBastaDesde24Dp() {
        assertEquals(Next, direction(-24f, velocityDp = -1_000f))
        assertEquals(Previous, direction(30f, velocityDp = 1_500f))
        assertNull(direction(-23.9f, velocityDp = -3_000f))
    }

    @Test
    fun unaVelocidadEnSentidoContrarioNoCuentaComoRapido() {
        assertNull(direction(-40f, velocityDp = 2_000f))
        assertEquals(Next, direction(-80f, velocityDp = 2_000f))
    }

    @Test
    fun sinDesplazamientoNoHayCambio() {
        assertNull(direction(0f, velocityDp = 5_000f))
    }

    @Test
    fun enUnIdiomaDeDerechaAIzquierdaLosSentidosSeInvierten() {
        assertEquals(Previous, direction(-64f, isRtl = true))
        assertEquals(Next, direction(64f, isRtl = true))
    }

    @Test
    fun respetaLosLimitesDelSelector() {
        assertNull(direction(-100f, canGoNext = false))
        assertEquals(Previous, direction(100f, canGoNext = false))
        assertNull(direction(100f, canGoPrevious = false))
    }
}
