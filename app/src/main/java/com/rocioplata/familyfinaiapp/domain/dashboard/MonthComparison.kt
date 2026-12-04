package com.rocioplata.familyfinaiapp.domain.dashboard

import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Money
import java.math.BigDecimal

/**
 * Comparación del total del tipo activo con el mes anterior (RF-06): el indicador «−4,8 % vs mes anterior».
 * En el mes en curso compara el mismo tramo de días de los dos meses; en un mes pasado, los meses completos.
 */
data class MonthComparison(
    /** Total del mes mostrado en el tramo comparado. */
    val current: Money,
    /** Total del mes anterior en el mismo tramo: la base de la variación; nunca cero. */
    val previous: Money,
    /** (actual − anterior) / anterior, en porcentaje con un decimal y redondeo `HALF_UP`; negativa si bajó. */
    val variationPercent: BigDecimal,
    val direction: ChangeDirection,
    val outcome: ChangeOutcome,
)
