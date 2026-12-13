package com.rocioplata.familyfinaiapp.domain.proposals

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class ConceptKeyTest {
    @Test
    fun ignoraMayusculasTildesYEspaciosSobrantes() {
        assertEquals("cafe la pena", ConceptKey.of("  Café   LA  Peña "))
        assertEquals(ConceptKey.of("Netflix"), ConceptKey.of("NETFLIX"))
        assertEquals(ConceptKey.of("Peluquería"), ConceptKey.of("peluqueria"))
    }

    @Test
    fun noAgrupaConceptosParecidos() {
        assertNotEquals(ConceptKey.of("Uber"), ConceptKey.of("Uber Trip"))
    }

    @Test
    fun espaciosInternosDeCualquierTipoCuentanComoUno() {
        assertEquals("luz agua", ConceptKey.of("Luz\t\nagua"))
    }
}
