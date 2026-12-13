package com.rocioplata.familyfinaiapp.domain.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantHistoryTest {
    private fun user(text: String) = AssistantTurn(AssistantRole.USER, text)
    private fun assistant(text: String) = AssistantTurn(AssistantRole.ASSISTANT, text)

    /** [count] pares «p<i>»/«r<i>», el más antiguo primero. */
    private fun pairs(count: Int, size: Int = 1) = (1..count).flatMap { i ->
        listOf(user("p$i".padEnd(size, 'x')), assistant("r$i".padEnd(size, 'x')))
    }

    @Test
    fun vacia_noEnviaNada() = assertEquals(emptyList<AssistantTurn>(), AssistantHistory.recent(emptyList()))

    @Test
    fun cabe_entera_enOrdenCronologico() {
        val turns = pairs(3)
        assertEquals(turns, AssistantHistory.recent(turns))
    }

    @Test
    fun conMasDe10Turnos_enviaLos5ParesMasRecientes() {
        val result = AssistantHistory.recent(pairs(6))
        assertEquals(10, result.size)
        assertEquals("p2", result.first().content)
        assertEquals("r6", result.last().content)
    }

    @Test
    fun exactamente4000Caracteres_cabe_y4001NoCabe() {
        // Dos pares de 1.000 + 1.000 = 4.000 justos.
        val exact = pairs(2, size = 1_000)
        assertEquals(exact, AssistantHistory.recent(exact))

        val over = listOf(user("p0"), assistant("r")) + exact
        // El par antiguo ya no cabe: se quedan los dos recientes.
        assertEquals(exact, AssistantHistory.recent(over))
    }

    @Test
    fun cuentaYEnviaElContenidoRecortado() {
        val turns = listOf(user("  hola  "), assistant(" respuesta "))
        assertEquals(listOf(user("hola"), assistant("respuesta")), AssistantHistory.recent(turns))
        // 2.000 + 2.000 con espacios alrededor sigue cabiendo porque se cuentan recortados.
        val padded = listOf(user(" " + "a".repeat(2_000) + " "), assistant(" " + "b".repeat(2_000) + " "))
        assertEquals(2, AssistantHistory.recent(padded).size)
    }

    @Test
    fun unParQueNoCabe_cortaAhi_sinSaltarAUnoMasAntiguo() {
        val turns = listOf(user("viejo"), assistant("corto")) + listOf(user("a".repeat(3_000)), assistant("b".repeat(1_500)))
        assertEquals(emptyList<AssistantTurn>(), AssistantHistory.recent(turns))
    }
}
