package com.rocioplata.familyfinaiapp.domain.proposals

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetMonths
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.YearMonth
import kotlin.math.abs

/**
 * Propuestas de la bandeja (019), puras y con aritmética entera. Solo cuentan los movimientos en la moneda de la
 * familia. Orden (RF-03): recurrentes que faltan por día habitual, presupuestos y ordenar categorías (más movimientos
 * afectados primero); las descartadas no salen.
 */
object ProposalsCalculator {
    const val PREVIOUS_MONTHS = 3

    /** Días de margen tras el día habitual antes de dar por faltante un recurrente (P-04). */
    private const val RECURRING_GRACE_DAYS = 3

    /** Variación admitida entre montos de un recurrente: 1/10 = 10 % del más reciente (P-04). */
    private const val RECURRING_TOLERANCE_DIVISOR = 10L

    /** Los presupuestos del mes siguiente se proponen cuando faltan estos días o menos para fin de mes (P-05). */
    private const val NEXT_MONTH_WINDOW_DAYS = 7

    /** Meses con gasto (de los anteriores) que necesita una categoría para proponer su presupuesto (P-06). */
    private const val MIN_MONTHS_WITH_SPENDING = 2

    /** Cifras significativas del límite propuesto (P-06). */
    private val LIMIT_ROUNDING = MathContext(2, RoundingMode.CEILING)

    /** Movimientos de un concepto necesarios para proponer ordenarlo (P-08)… */
    private const val MIN_CONCEPT_MOVEMENTS = 4

    /** …y parte mínima en la categoría habitual: 3/4 = 75 % (P-08). */
    private const val HABITUAL_SHARE_NUMERATOR = 3
    private const val HABITUAL_SHARE_DENOMINATOR = 4

    private val newestFirst = compareByDescending<Movement> { it.date }.thenByDescending { it.createdAt }

    fun proposals(input: ProposalsInput): List<Proposal> {
        val currency = input.familyCurrency ?: return emptyList()
        val data = Data(
            current = input.current.filter { it.amount.currency == currency },
            previous = input.previous.map { month -> month.filter { it.amount.currency == currency } },
            categories = input.categories.associateBy { it.id },
        )
        return (
            missingRecurring(input, data) +
                listOfNotNull(budgetPlan(input, data, currency)) +
                recategorize(data)
            ).filterNot { it.key in input.dismissed }
    }

    private fun missingRecurring(input: ProposalsInput, data: Data): List<Proposal.MissingRecurring> {
        val month = YearMonth.from(input.today)
        val registeredThisMonth = data.current
            .filter { it.type == MovementType.EXPENSE }
            .mapTo(HashSet()) { ConceptKey.of(it.title) }
        val byMonth = data.previous.map { movements ->
            // Las transferencias entre familias tienen su propia propuesta (RF-08 de la 021).
            movements.filter { it.type == MovementType.EXPENSE && it.transfer == null }.groupBy { ConceptKey.of(it.title) to it.categoryId }
        }
        val candidates = byMonth.flatMapTo(LinkedHashSet()) { it.keys }
        return candidates.mapNotNull { group ->
            val (concept, categoryId) = group
            if (concept.isEmpty() || concept in registeredThisMonth) return@mapNotNull null
            val occurrences = byMonth.map { it[group] ?: return@mapNotNull null }.flatten()
            val latest = occurrences.minWith(newestFirst)
            if (!occurrences.all { it.amount.isWithinToleranceOf(latest.amount) }) return@mapNotNull null
            val usualDay = occurrences.maxOf { it.date.dayOfMonth }.coerceAtMost(input.today.lengthOfMonth())
            if (input.today.dayOfMonth <= usualDay + RECURRING_GRACE_DAYS) return@mapNotNull null
            val category = data.categories[categoryId] ?: return@mapNotNull null
            Proposal.MissingRecurring(
                key = "recurring|$concept|$categoryId|$month",
                title = latest.title.trim(),
                category = category,
                tagId = latest.tagId,
                paymentMethodId = latest.paymentMethodId,
                lastAmount = latest.amount,
                usualDay = usualDay,
            )
        }.sortedWith(compareBy({ it.usualDay }, { ConceptKey.of(it.title) }))
    }

    private fun Money.isWithinToleranceOf(reference: Money): Boolean =
        Math.multiplyExact(abs(amountMinor - reference.amountMinor), RECURRING_TOLERANCE_DIVISOR) <= reference.amountMinor

    private fun budgetPlan(input: ProposalsInput, data: Data, currency: String): Proposal.BudgetPlan? {
        val month = budgetTargetMonth(input) ?: return null
        val items = input.categories
            .filter { it.type == CategoryType.EXPENSE && it.status == CategoryStatus.ACTIVE }
            .mapNotNull { category ->
                val monthly = data.previous.map { movements ->
                    movements.filter { it.type == MovementType.EXPENSE && it.categoryId == category.id }
                        .fold(0L) { total, movement -> Math.addExact(total, movement.amount.amountMinor) }
                }
                if (monthly.count { it > 0 } < MIN_MONTHS_WITH_SPENDING) return@mapNotNull null
                BudgetPlanItem(category, Money(proposedLimit(monthly.sum()), currency))
            }
        if (items.isEmpty()) return null
        return Proposal.BudgetPlan(key = "budgets|$month", month = month, items = items)
    }

    /** El mes en curso si está vacío; si no, el siguiente cuando el mes está por terminar y el siguiente está vacío. */
    private fun budgetTargetMonth(input: ProposalsInput): YearMonth? {
        val current = YearMonth.from(input.today)
        val currentBudgets = input.currentBudgets ?: return null
        if (currentBudgets.isEmpty()) return current.takeIf { BudgetMonths.isEditable(it, current) }
        val daysLeft = input.today.lengthOfMonth() - input.today.dayOfMonth
        if (daysLeft > NEXT_MONTH_WINDOW_DAYS) return null
        val next = current.plusMonths(1)
        return next.takeIf { input.nextBudgets.isEmptyList() && BudgetMonths.isEditable(it, current) }
    }

    private fun List<Budget>?.isEmptyList() = this != null && isEmpty()

    /** Promedio de los meses anteriores (redondeado hacia arriba) y luego hacia arriba a dos cifras significativas. */
    internal fun proposedLimit(totalMinor: Long): Long {
        val average = Math.floorDiv(Math.addExact(totalMinor, PREVIOUS_MONTHS - 1L), PREVIOUS_MONTHS.toLong())
        return BigDecimal.valueOf(average).round(LIMIT_ROUNDING).longValueExact()
    }

    private fun recategorize(data: Data): List<Proposal.Recategorize> {
        // Ni cuentan para la categoría habitual ni se proponen mover: se cambian desde su formulario (RF-08 de la 021).
        val all = (data.current + data.previous.flatten()).filter { it.transfer == null }
        return all.groupBy { ConceptKey.of(it.title) to it.type }
            .mapNotNull { (group, movements) ->
                val (concept, type) = group
                if (concept.isEmpty() || movements.size < MIN_CONCEPT_MOVEMENTS) return@mapNotNull null
                val byCategory = movements.groupBy { it.categoryId }
                val (targetId, habitual) = byCategory.maxBy { it.value.size }
                if (habitual.size * HABITUAL_SHARE_DENOMINATOR < movements.size * HABITUAL_SHARE_NUMERATOR) {
                    return@mapNotNull null
                }
                val target = data.categories[targetId]?.takeIf { it.status == CategoryStatus.ACTIVE }
                    ?: return@mapNotNull null
                val outside = movements.filter { it.categoryId != targetId }
                if (outside.isEmpty()) return@mapNotNull null
                Proposal.Recategorize(
                    key = "recategorize|$concept|$type|$targetId",
                    title = movements.minWith(newestFirst).title.trim(),
                    type = type,
                    target = target,
                    targetTagId = targetTag(habitual, target),
                    movements = outside.sortedWith(newestFirst),
                    habitualCount = habitual.size,
                )
            }
            .sortedWith(compareByDescending<Proposal.Recategorize> { it.movements.size }.thenBy { ConceptKey.of(it.title) })
    }

    /** La etiqueta más frecuente en la categoría habitual (empate: la del más reciente), si sigue activa. */
    private fun targetTag(habitual: List<Movement>, target: Category): String? {
        val counts = habitual.groupingBy { it.tagId }.eachCount()
        val top = counts.values.max()
        val tagId = habitual.sortedWith(newestFirst).first { counts[it.tagId] == top }.tagId ?: return null
        return tagId.takeIf { id -> target.tags.any { it.id == id && it.status == TagStatus.ACTIVE } }
    }

    private class Data(
        val current: List<Movement>,
        val previous: List<List<Movement>>,
        val categories: Map<String, Category>,
    )
}
