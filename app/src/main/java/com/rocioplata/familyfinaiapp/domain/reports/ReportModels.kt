package com.rocioplata.familyfinaiapp.domain.reports

import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.Variation
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import java.math.BigDecimal
import java.time.YearMonth

/** Cómo se agrupan los montos del desglose (RF-03). */
enum class ReportGrouping { CATEGORY, TAG, PAYMENT_METHOD }

/**
 * Valores elegidos en cada filtro (RF-04): dentro de un filtro basta uno; entre filtros deben cumplirse todos; un
 * filtro vacío no acota. En etiquetas y medios de pago, `null` es «Sin etiqueta» y «Sin medio de pago».
 */
data class ReportFilters(
    val categoryIds: Set<String> = emptySet(),
    val tagIds: Set<String?> = emptySet(),
    val paymentMethodIds: Set<String?> = emptySet(),
) {
    val isEmpty: Boolean get() = categoryIds.isEmpty() && tagIds.isEmpty() && paymentMethodIds.isEmpty()
}

data class ReportQuery(
    val type: MovementType = MovementType.EXPENSE,
    val grouping: ReportGrouping = ReportGrouping.CATEGORY,
    val filters: ReportFilters = ReportFilters(),
)

/** Catálogos con los que se nombran los grupos; incluyen lo archivado. */
data class ReportCatalog(
    val categories: List<Category>,
    val paymentMethods: List<PaymentMethod>,
)

/** Identidad de un grupo: sirve también para listar los movimientos que suman su monto (RF-05). */
sealed interface GroupKey {
    data class OfCategory(val categoryId: String) : GroupKey
    data class OfTag(val categoryId: String, val tagId: String) : GroupKey
    data object NoTag : GroupKey
    data class OfPaymentMethod(val paymentMethodId: String) : GroupKey
    data object NoPaymentMethod : GroupKey

    /** El id del movimiento no está en su catálogo: se agrupa aparte para que los grupos sumen el total. */
    data object Unavailable : GroupKey
}

/** El mes elegido frente al comparado, en el tramo comparable de los dos (RF-06). */
data class ReportComparison(
    val current: Money,
    val compared: Money,
    /** [current] menos [compared]. */
    val difference: Money,
    /** Nula si [compared] es cero: no hay base para un porcentaje. */
    val variation: Variation?,
    /** Como [variation], pero también cuando no hay porcentaje porque antes no hubo. */
    val direction: ChangeDirection,
    val outcome: ChangeOutcome,
)

data class ReportGroup(
    val key: GroupKey,
    /** Nulo en «Sin etiqueta», «Sin medio de pago» y «No disponible». */
    val name: String?,
    /** Solo en una etiqueta: la categoría a la que pertenece. */
    val categoryName: String?,
    val isArchived: Boolean,
    /** Monto del mes elegido completo. */
    val amount: Money,
    /** Porcentaje de [amount] sobre el total, con un decimal. */
    val share: BigDecimal,
    /** Nula si no hay comparación disponible. */
    val comparison: ReportComparison?,
)

sealed interface ComparisonStatus {
    data class Available(
        val total: ReportComparison,
        /** Último día comparado en los dos meses si alguno es el en curso; nulo si son meses completos. */
        val lastDay: Int?,
    ) : ComparisonStatus

    /** No hay datos del mes comparado. */
    data object NoData : ComparisonStatus

    /** El mes comparado tiene montos en otra moneda: no se comparan. */
    data object OtherCurrency : ComparisonStatus
}

data class Report(
    val total: Money,
    /** Ordenados por monto descendente y, a igualdad, por nombre. */
    val groups: List<ReportGroup>,
    val comparison: ComparisonStatus,
    /** El mes elegido no tiene movimientos del tipo. */
    val isMonthEmpty: Boolean,
    /** Tiene movimientos del tipo, pero los filtros no dejan ninguno. */
    val isFilterEmpty: Boolean,
)

sealed interface ReportResult {
    data class Valid(val report: Report) : ReportResult

    /** El mes elegido tiene montos en más de una moneda: no se suman. */
    data object MixedCurrencies : ReportResult

    /** Sin movimientos y sin moneda de la familia. */
    data object UnknownCurrency : ReportResult
}

sealed interface TrendValue {
    data class Amount(val amount: Money) : TrendValue
    data object NoData : TrendValue
    data object OtherCurrency : TrendValue
}

data class TrendPoint(
    val month: YearMonth,
    val value: TrendValue,
    /** El mes en curso, que todavía no terminó. */
    val isPartial: Boolean,
)
