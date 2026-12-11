package com.rocioplata.familyfinaiapp.domain.ai

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class AiReviewTest {
    private val today = LocalDate.of(2026, 12, 8)
    private val now = Instant.parse("2026-12-08T15:00:00Z")

    @Test
    fun elTextoVacioOSoloEspaciosNoEsValido() {
        assertFalse(AiReview.isValidText(""))
        assertFalse(AiReview.isValidText("   \n "))
    }

    @Test
    fun elTextoDeUnoA500CaracteresEsValido() {
        assertTrue(AiReview.isValidText("a"))
        assertTrue(AiReview.isValidText("a".repeat(500)))
    }

    @Test
    fun elTextoDe501CaracteresNoEsValido_peroLosEspaciosDeLosExtremosNoCuentan() {
        assertFalse(AiReview.isValidText("a".repeat(501)))
        assertTrue(AiReview.isValidText("  " + "a".repeat(500) + "  "))
    }

    @Test
    fun loDictadoConElCampoVacioEsElTextoDelCampo() {
        assertEquals("gasté 18500 en farmacia", AiReview.appendDictation("", "gasté 18500 en farmacia"))
    }

    @Test
    fun loDictadoSeAnadeAlFinalSeparadoPorUnEspacio() {
        assertEquals("almuerzo 12500 con tarjeta", AiReview.appendDictation("almuerzo", "12500 con tarjeta"))
    }

    @Test
    fun siElCampoTerminaEnEspacioOSaltoDeLineaNoSeDuplicaElSeparador() {
        assertEquals("almuerzo 12500", AiReview.appendDictation("almuerzo ", "12500"))
        assertEquals("almuerzo\n12500", AiReview.appendDictation("almuerzo\n", "12500"))
    }

    @Test
    fun loDictadoSeRecortaYSiQuedaVacioElCampoNoCambia() {
        assertEquals("almuerzo 12500", AiReview.appendDictation("almuerzo", "  12500 \n"))
        assertEquals("almuerzo", AiReview.appendDictation("almuerzo", "   "))
    }

    @Test
    fun loDictadoQuePasaDe500SeAnadeEntero() {
        val current = "a".repeat(495)
        val result = AiReview.appendDictation(current, "farmacia")
        assertEquals("$current farmacia", result)
        assertEquals(504, result.length)
        assertFalse(AiReview.isValidText(result))
    }

    @Test
    fun laConfianzaEsBajaPorDebajoDe07() {
        assertTrue(AiReview.isLowConfidence(suggestion(confidence = 0.69)))
        assertFalse(AiReview.isLowConfidence(suggestion(confidence = 0.7)))
    }

    @Test
    fun elMontoEnOtraMonedaSeDetecta() {
        assertFalse(AiReview.isOtherCurrency(suggestion(currency = "CLP"), "CLP"))
        assertTrue(AiReview.isOtherCurrency(suggestion(currency = "CLP"), "USD"))
    }

    @Test
    fun laFechaDeHoyOPasadaSeConserva_yLaFuturaPasaAHoy() {
        assertEquals(today, AiReview.reviewDate(suggestion(date = today), today))
        assertEquals(today.minusDays(1), AiReview.reviewDate(suggestion(date = today.minusDays(1)), today))
        assertEquals(today, AiReview.reviewDate(suggestion(date = today.plusDays(1)), today))
    }

    @Test
    fun venceJustoEnExpiresAt() {
        assertFalse(AiReview.isExpired(suggestion(expiresAt = now.plusMillis(1)), now))
        assertTrue(AiReview.isExpired(suggestion(expiresAt = now), now))
        assertTrue(AiReview.isExpired(suggestion(expiresAt = now.minusSeconds(1)), now))
    }

    @Test
    fun lasPendientesVisiblesOmitenLasVencidas_yVanDeLaMasRecienteALaMasAntigua() {
        val older = suggestion(id = "older", expiresAt = now.plusSeconds(60))
        val newer = suggestion(id = "newer", expiresAt = now.plusSeconds(3600))
        val expired = suggestion(id = "expired", expiresAt = now)

        val visible = AiReview.visiblePending(listOf(older, expired, newer), now)

        assertEquals(listOf("newer", "older"), visible.map { it.id })
    }

    @Test
    fun elTextoNoApareceEnToString() {
        val text = suggestion(rawText = "almuerzo con Ana 12000").toString()

        assertFalse(text.contains("almuerzo"))
    }

    private fun suggestion(
        id: String = "s1",
        confidence: Double = 0.8,
        currency: String = "CLP",
        date: LocalDate = today,
        expiresAt: Instant = now.plusSeconds(3600),
        rawText: String = "texto",
    ) = AiSuggestion(
        id = id,
        type = MovementType.EXPENSE,
        amount = Money(12_000, currency),
        categoryId = null,
        tagId = null,
        date = date,
        title = null,
        confidence = confidence,
        expiresAt = expiresAt,
        input = SuggestionInput.Text(rawText),
    )
}
