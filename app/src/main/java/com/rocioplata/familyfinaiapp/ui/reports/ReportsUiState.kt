package com.rocioplata.familyfinaiapp.ui.reports

import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.reports.Report
import com.rocioplata.familyfinaiapp.domain.reports.ReportFilterOptions
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import java.time.YearMonth

sealed interface ReportsContentState {
    data object Loading : ReportsContentState

    /** Faltan los datos del mes o los catálogos y el último intento falló, o los montos no se pueden sumar. */
    data object Error : ReportsContentState

    data class Content(
        val report: Report,
        /** La última descarga completa del mes tiene más de 24 h. */
        val isStale: Boolean,
        val isRefreshing: Boolean,
    ) : ReportsContentState
}

/** La selección se muestra también al cargar o fallar, para poder cambiarla. */
data class ReportsUiState(
    val month: YearMonth,
    /** No hay meses futuros (RF-02). */
    val canGoNext: Boolean,
    val isCurrentMonth: Boolean,
    val type: MovementType,
    val grouping: ReportGrouping,
    val content: ReportsContentState,
    /** Vacías mientras no haya catálogos. */
    val filterOptions: ReportFilterOptions = ReportFilterOptions(),
    val isFilterSheetOpen: Boolean = false,
)
