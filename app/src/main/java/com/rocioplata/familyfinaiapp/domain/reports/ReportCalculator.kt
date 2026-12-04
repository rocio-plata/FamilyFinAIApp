package com.rocioplata.familyfinaiapp.domain.reports

import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.sum
import com.rocioplata.familyfinaiapp.domain.money.variationOf
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Collator
import java.time.LocalDate
import java.time.YearMonth

/**
 * Reglas de «Reportes» (RF-01, RF-03 a RF-07), puras: sin Android, sin red y sin estado. Los importes son enteros en
 * la unidad menor; los porcentajes usan `BigDecimal`, nunca coma flotante.
 */
object ReportCalculator {
    /**
     * Desglose del mes [month] comparado con [comparedMonth]. [movements] son todos los del mes elegido y
     * [comparedMovements] todos los del comparado, nulos si no hay datos de él. La moneda es la de los movimientos
     * del mes y, si no hay ninguno, [familyCurrency].
     */
    fun report(
        month: YearMonth,
        movements: List<Movement>,
        comparedMonth: YearMonth,
        comparedMovements: List<Movement>?,
        query: ReportQuery,
        catalog: ReportCatalog,
        today: LocalDate,
        familyCurrency: String?,
    ): ReportResult {
        val currencies = movements.map { it.amount.currency }.distinct()
        if (currencies.size > 1) return ReportResult.MixedCurrencies
        val currency = currencies.singleOrNull() ?: familyCurrency ?: return ReportResult.UnknownCurrency

        val selected = movements.matching(query)
        val total = selected.totalIn(currency)
        val otherCurrency = comparedMovements?.any { it.amount.currency != currency } == true
        // Los dos meses se recortan al mismo día si alguno es el en curso (misma regla que el dashboard).
        val lastDay = today.dayOfMonth.takeIf { YearMonth.from(today).let { it == month || it == comparedMonth } }
        val compared = comparedMovements?.takeUnless { otherCurrency }?.matching(query)?.upTo(lastDay)
        val currentRange = selected.upTo(lastDay)

        val lookup = Lookup(catalog, query.grouping)
        val amounts = selected.groupBy(lookup::keyOf)
        val currentAmounts = currentRange.groupBy(lookup::keyOf)
        val comparedAmounts = compared?.groupBy(lookup::keyOf)

        // Aparecen los grupos con monto en el mes elegido y los que solo lo tienen en el tramo comparado.
        val keys = amounts.keys + comparedAmounts?.keys.orEmpty()
        val groups = keys.map { key ->
            val amount = amounts[key].orEmpty().totalIn(currency)
            val description = lookup.describe(key)
            ReportGroup(
                key = key,
                name = description.name,
                categoryName = description.categoryName,
                isArchived = description.isArchived,
                amount = amount,
                share = shareOf(amount, total),
                comparison = comparedAmounts?.let {
                    comparisonOf(currentAmounts[key].orEmpty().totalIn(currency), it[key].orEmpty().totalIn(currency), query.type)
                },
            )
        }

        val comparison = when {
            otherCurrency -> ComparisonStatus.OtherCurrency
            compared == null -> ComparisonStatus.NoData
            else -> ComparisonStatus.Available(
                comparisonOf(currentRange.totalIn(currency), compared.totalIn(currency), query.type),
                lastDay,
            )
        }
        val isMonthEmpty = movements.none { it.type == query.type }
        return ReportResult.Valid(
            Report(
                total = total,
                groups = sorted(groups),
                comparison = comparison,
                isMonthEmpty = isMonthEmpty,
                isFilterEmpty = !isMonthEmpty && selected.isEmpty(),
            ),
        )
    }

    /**
     * Los movimientos que suman un monto (RF-05): los del tipo que pasan los filtros y, si se indica [group], los de
     * ese grupo; sin él, los del total. Conserva el orden recibido.
     */
    fun movementsOf(
        movements: List<Movement>,
        query: ReportQuery,
        catalog: ReportCatalog,
        group: GroupKey?,
    ): List<Movement> {
        val selected = movements.matching(query)
        if (group == null) return selected
        val lookup = Lookup(catalog, query.grouping)
        return selected.filter { lookup.keyOf(it) == group }
    }

    /**
     * Un valor por cada mes de [months], con el tipo y los filtros de [query] (RF-07). [movementsByMonth] no tiene
     * (o tiene nulo en) los meses sin datos, que no valen cero.
     */
    fun trend(
        months: List<YearMonth>,
        movementsByMonth: Map<YearMonth, List<Movement>?>,
        query: ReportQuery,
        currency: String,
        today: LocalDate,
    ): List<TrendPoint> = months.map { month ->
        val movements = movementsByMonth[month]
        val value = when {
            movements == null -> TrendValue.NoData
            movements.any { it.amount.currency != currency } -> TrendValue.OtherCurrency
            else -> TrendValue.Amount(movements.matching(query).totalIn(currency))
        }
        TrendPoint(month, value, isPartial = month == YearMonth.from(today))
    }

    private fun List<Movement>.matching(query: ReportQuery): List<Movement> {
        val filters = query.filters
        return filter {
            it.type == query.type &&
                (filters.categoryIds.isEmpty() || it.categoryId in filters.categoryIds) &&
                (filters.tagIds.isEmpty() || it.tagId in filters.tagIds) &&
                (filters.paymentMethodIds.isEmpty() || it.paymentMethodId in filters.paymentMethodIds)
        }
    }

    private fun List<Movement>.upTo(lastDay: Int?): List<Movement> =
        if (lastDay == null) this else filter { it.date.dayOfMonth <= lastDay }

    private fun List<Movement>.totalIn(currency: String): Money = map { it.amount }.sum(currency)

    private fun comparisonOf(current: Money, compared: Money, type: MovementType): ReportComparison {
        val higherIsBetter = type == MovementType.INCOME
        val difference = current - compared
        val variation = variationOf(current, compared, higherIsBetter)
        // Sin porcentaje (base cero) la dirección la da la diferencia.
        val direction = variation?.direction ?: when {
            difference.amountMinor > 0 -> ChangeDirection.UP
            difference.amountMinor < 0 -> ChangeDirection.DOWN
            else -> ChangeDirection.UNCHANGED
        }
        val outcome = variation?.outcome ?: when {
            direction == ChangeDirection.UNCHANGED -> ChangeOutcome.NEUTRAL
            (direction == ChangeDirection.UP) == higherIsBetter -> ChangeOutcome.FAVORABLE
            else -> ChangeOutcome.UNFAVORABLE
        }
        return ReportComparison(current, compared, difference, variation, direction, outcome)
    }

    private fun shareOf(amount: Money, total: Money): BigDecimal {
        if (total.amountMinor == 0L) return BigDecimal.ZERO.setScale(SHARE_SCALE)
        return BigDecimal.valueOf(amount.amountMinor)
            .multiply(BigDecimal(100))
            .divide(BigDecimal.valueOf(total.amountMinor), SHARE_SCALE, RoundingMode.HALF_UP)
    }

    // A igualdad de monto, por nombre según el idioma del dispositivo; los grupos sin nombre, al final.
    private fun sorted(groups: List<ReportGroup>): List<ReportGroup> {
        val collator = Collator.getInstance()
        return groups.sortedWith(
            compareByDescending<ReportGroup> { it.amount.amountMinor }
                .thenBy { it.name == null }
                .thenBy(collator::compare) { it.name.orEmpty() }
                .thenBy(collator::compare) { it.categoryName.orEmpty() },
        )
    }

    private data class Description(val name: String?, val categoryName: String? = null, val isArchived: Boolean = false)

    /** A qué grupo pertenece cada movimiento según la agrupación, y cómo se llama ese grupo. */
    private class Lookup(catalog: ReportCatalog, private val grouping: ReportGrouping) {
        private val categories = catalog.categories.associateBy { it.id }
        private val paymentMethods = catalog.paymentMethods.associateBy { it.id }

        fun keyOf(movement: Movement): GroupKey = when (grouping) {
            ReportGrouping.CATEGORY ->
                if (movement.categoryId in categories) GroupKey.OfCategory(movement.categoryId) else GroupKey.Unavailable
            ReportGrouping.TAG -> {
                val tagId = movement.tagId
                when {
                    tagId == null -> GroupKey.NoTag
                    categories[movement.categoryId]?.tags?.any { it.id == tagId } == true ->
                        GroupKey.OfTag(movement.categoryId, tagId)
                    else -> GroupKey.Unavailable
                }
            }
            ReportGrouping.PAYMENT_METHOD -> {
                val methodId = movement.paymentMethodId
                when (methodId) {
                    null -> GroupKey.NoPaymentMethod
                    in paymentMethods -> GroupKey.OfPaymentMethod(methodId)
                    else -> GroupKey.Unavailable
                }
            }
        }

        // Solo recibe claves que salieron de [keyOf], así que lo que nombran está en el catálogo.
        fun describe(key: GroupKey): Description = when (key) {
            is GroupKey.OfCategory -> categories.getValue(key.categoryId).let {
                Description(it.name, isArchived = it.status == CategoryStatus.DEPRECATED)
            }
            is GroupKey.OfTag -> {
                val category = categories.getValue(key.categoryId)
                val tag = category.tags.first { it.id == key.tagId }
                Description(
                    name = tag.name,
                    categoryName = category.name,
                    isArchived = tag.status == TagStatus.DEPRECATED || category.status == CategoryStatus.DEPRECATED,
                )
            }
            is GroupKey.OfPaymentMethod -> paymentMethods.getValue(key.paymentMethodId).let {
                Description(it.name, isArchived = it.status == PaymentMethodStatus.DEPRECATED)
            }
            GroupKey.NoTag, GroupKey.NoPaymentMethod, GroupKey.Unavailable -> Description(name = null)
        }
    }

    private const val SHARE_SCALE = 1
}
