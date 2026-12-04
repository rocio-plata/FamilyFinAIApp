package com.rocioplata.familyfinaiapp.ui.reports

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.reports.Report
import com.rocioplata.familyfinaiapp.domain.reports.ReportFilterOptions
import com.rocioplata.familyfinaiapp.domain.reports.ReportGroup
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import com.rocioplata.familyfinaiapp.domain.reports.TrendPoint
import com.rocioplata.familyfinaiapp.domain.reports.TrendValue
import com.rocioplata.familyfinaiapp.ui.movements.DayGroup
import java.time.YearMonth

/** Cuántos meses muestra el gráfico (RF-07). */
enum class TrendRange(val months: Int) { SIX(6), TWELVE(12) }

/** El gráfico mes a mes de lo filtrado, del más antiguo al mes elegido. */
data class ReportTrend(
    val points: List<TrendPoint>,
    /** Meses aún sin datos porque se están descargando: no son «sin datos». */
    val loadingMonths: Set<YearMonth> = emptySet(),
) {
    /** Meses que no se pudieron obtener: se señalan y se ofrece reintentar. */
    val hasMissingMonths: Boolean get() = points.any { it.value == TrendValue.NoData && it.month !in loadingMonths }
}

sealed interface ReportsContentState {
    data object Loading : ReportsContentState

    /** Faltan los datos del mes o los catálogos y el último intento falló, o los montos no se pueden sumar. */
    data object Error : ReportsContentState

    data class Content(
        val report: Report,
        /** La última descarga completa de alguno de los meses mostrados tiene más de 24 h. */
        val isStale: Boolean,
        val isRefreshing: Boolean,
        /** El mes comparado aún no tiene datos porque se está descargando. */
        val isComparisonLoading: Boolean = false,
        val trend: ReportTrend = ReportTrend(emptyList()),
    ) : ReportsContentState
}

/** Los movimientos que componen un monto tocado (RF-05). */
data class ReportAmountList(
    /** El grupo tocado; nulo si se tocó el total. */
    val group: ReportGroup?,
    /** Suma de lo listado. */
    val total: Money,
    /** Vacío si ya no queda ninguno (se editaron o eliminaron). */
    val days: List<DayGroup>,
)

/** La selección se muestra también al cargar o fallar, para poder cambiarla. */
data class ReportsUiState(
    val month: YearMonth,
    /** No hay meses futuros (RF-02). */
    val canGoNext: Boolean,
    val isCurrentMonth: Boolean,
    /** El mes con el que se compara (RF-06); nunca es el elegido. */
    val comparedMonth: YearMonth,
    val canGoNextCompared: Boolean,
    val type: MovementType,
    val grouping: ReportGrouping,
    val content: ReportsContentState,
    /** Vacías mientras no haya catálogos. */
    val filterOptions: ReportFilterOptions = ReportFilterOptions(),
    val trendRange: TrendRange = TrendRange.SIX,
    val isFilterSheetOpen: Boolean = false,
    /** No nulo mientras se muestra la lista de un monto en lugar del desglose. */
    val amountList: ReportAmountList? = null,
)
