package com.rocioplata.familyfinaiapp.ui.ai

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class AiTextsTest {

    @Test
    fun `quita el punto de una abreviatura al final`() {
        assertEquals("12:00 a. m", beforeFinalPeriod("12:00 a. m."))
    }

    @Test
    fun `deja igual lo que no termina en punto`() {
        assertEquals("00:00", beforeFinalPeriod("00:00"))
        assertEquals("12:00 AM", beforeFinalPeriod("12:00 AM"))
    }

    @Test
    fun `la hora de 12 horas en español de Chile no deja dos puntos al final de la frase`() {
        val time = DateTimeFormatter.ofPattern("h:mm a", Locale.forLanguageTag("es-CL"))
            .format(LocalDateTime.of(2026, 12, 16, 0, 0))

        // El formato separa «a.» y «m.» con un espacio duro.
        assertEquals("Se renueva mañana a las 12:00 a.\u00A0m.", "Se renueva mañana a las ${beforeFinalPeriod(time)}.")
    }
}
