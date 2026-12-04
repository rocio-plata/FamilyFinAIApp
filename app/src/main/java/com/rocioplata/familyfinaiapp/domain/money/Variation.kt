package com.rocioplata.familyfinaiapp.domain.money

import java.math.BigDecimal
import java.math.RoundingMode

/** Hacia dónde se movió un monto respecto de su base. */
enum class ChangeDirection { UP, DOWN, UNCHANGED }

/** Si el cambio es bueno o malo para la familia: gastos que bajan o ingresos que suben son favorables (RF-06 de la 008). */
enum class ChangeOutcome { FAVORABLE, UNFAVORABLE, NEUTRAL }

/** Variación de un monto respecto de su base, para el dashboard y los reportes. */
data class Variation(
    /** (actual − base) / base, en porcentaje con un decimal y redondeo `HALF_UP`; negativa si bajó. */
    val percent: BigDecimal,
    val direction: ChangeDirection,
    val outcome: ChangeOutcome,
)

/**
 * Nula si la base [previous] es cero. Un cambio que redondea a 0,0 % es [ChangeDirection.UNCHANGED] y neutro.
 * [higherIsBetter] es verdadero para los ingresos y falso para los gastos. Los dos montos van en la misma moneda.
 */
fun variationOf(current: Money, previous: Money, higherIsBetter: Boolean): Variation? {
    require(current.currency == previous.currency) { "No se comparan monedas distintas" }
    if (previous.amountMinor == 0L) return null
    // La resta se hace en BigDecimal: no puede desbordar.
    val percent = BigDecimal.valueOf(current.amountMinor).subtract(BigDecimal.valueOf(previous.amountMinor))
        .multiply(BigDecimal(100))
        .divide(BigDecimal.valueOf(previous.amountMinor), PERCENT_SCALE, RoundingMode.HALF_UP)
    val direction = when (percent.signum()) {
        1 -> ChangeDirection.UP
        -1 -> ChangeDirection.DOWN
        else -> ChangeDirection.UNCHANGED
    }
    val outcome = when {
        direction == ChangeDirection.UNCHANGED -> ChangeOutcome.NEUTRAL
        (direction == ChangeDirection.UP) == higherIsBetter -> ChangeOutcome.FAVORABLE
        else -> ChangeOutcome.UNFAVORABLE
    }
    return Variation(percent, direction, outcome)
}

private const val PERCENT_SCALE = 1
