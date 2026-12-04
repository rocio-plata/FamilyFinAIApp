package com.rocioplata.familyfinaiapp.ui.reports

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.CategoryResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodResult
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsData
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsRepository
import com.rocioplata.familyfinaiapp.domain.reports.ReportCalculator
import com.rocioplata.familyfinaiapp.domain.reports.ReportCatalog
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import com.rocioplata.familyfinaiapp.domain.reports.ReportQuery
import com.rocioplata.familyfinaiapp.domain.reports.ReportResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.YearMonth

/**
 * Estado de «Reportes» de una familia (RF-01 a RF-03): mes, tipo y agrupación, y el desglose calculado con los
 * movimientos y catálogos de los repositorios, sin llamadas ni caché propias. La selección vive aquí: sobrevive a
 * girar la pantalla y a cambiar de pestaña. Se crea con una clave que incluye la sesión, la familia, las veces que
 * cambió la familia activa y la moneda.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(
    private val movements: MovementsRepository,
    private val categories: CategoriesRepository,
    private val paymentMethods: PaymentMethodsRepository,
    private val familyId: String,
    /** Moneda de la familia; solo se usa para el total de un mes sin movimientos. */
    private val currency: String?,
    private val dates: MovementDates,
    connectivity: ConnectivityObserver,
    /** El backend dijo que el usuario ya no puede operar en esta familia: que la pantalla la reevalúe. */
    private val onInsufficientRole: () -> Unit = {},
) : ViewModel() {
    private val selection = MutableStateFlow(Selection(dates.currentMonth()))
    private val refreshState = MutableStateFlow(RefreshState())
    private val monthJobs = mutableMapOf<YearMonth, Job>()
    private var catalogsJob: Job? = null

    // Como mucho tres meses descargándose a la vez: los demás esperan turno.
    private val downloads = Semaphore(MAX_PARALLEL_DOWNLOADS)

    private val monthData = selection.map { it.month }.flatMapLatest { shown ->
        movements.movements(familyId, shown).map { MonthData(shown, it) }
    }

    private val catalogs = combine(
        categories.categories(familyId),
        paymentMethods.paymentMethods(familyId),
    ) { categoryData, methodData -> Catalogs(categoryData, methodData) }

    val uiState: StateFlow<ReportsUiState> = combine(
        monthData,
        catalogs,
        selection,
        refreshState,
    ) { data, catalogs, selected, refresh -> buildState(data, catalogs, selected, refresh) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialState())

    init {
        refreshAll()
        viewModelScope.launch {
            connectivity.isOnline.drop(1).filter { it }.collect { refreshAll() }
        }
    }

    /** Al volver a primer plano o a la pestaña. Ignorado para lo que ya tiene una carga en curso. */
    fun onStart() = refreshAll()

    fun retry() = refreshAll()

    fun previousMonth() = showMonth(selection.value.month.minusMonths(1))

    /** Ignorado en el mes en curso: no hay meses futuros (RF-02). */
    fun nextMonth() {
        val month = selection.value.month
        if (canGoNext(month)) showMonth(month.plusMonths(1))
    }

    fun goToCurrentMonth() = showMonth(dates.currentMonth())

    fun selectType(type: MovementType) = selection.update { it.copy(type = type) }

    fun selectGrouping(grouping: ReportGrouping) = selection.update { it.copy(grouping = grouping) }

    private fun showMonth(month: YearMonth) {
        if (selection.value.month == month) return
        selection.update { it.copy(month = month) }
        refreshMonth(month)
    }

    private fun canGoNext(month: YearMonth) = month.isBefore(dates.currentMonth())

    private fun refreshAll() {
        refreshMonth(selection.value.month)
        refreshCatalogs()
    }

    private fun refreshMonth(month: YearMonth) {
        if (monthJobs[month]?.isActive == true) return
        // Se marca antes de lanzar la corrutina: un mes esperando turno ya cuenta como cargando.
        refreshState.update { it.copy(inFlight = it.inFlight + month) }
        monthJobs[month] = viewModelScope.launch {
            try {
                val result = downloads.withPermit { movements.refresh(familyId, month) }
                refreshState.update { it.copy(results = it.results + (month to result)) }
                if ((result as? MovementResult.Failure)?.failure == MovementFailure.NotAllowed) onInsufficientRole()
            } finally {
                refreshState.update { it.copy(inFlight = it.inFlight - month) }
            }
        }
    }

    private fun refreshCatalogs() {
        if (catalogsJob?.isActive == true) return
        refreshState.update { it.copy(catalogsFailed = false, isLoadingCatalogs = true) }
        catalogsJob = viewModelScope.launch {
            val categoriesJob = launch {
                if (categories.refresh(familyId) is CategoryResult.Failure) markCatalogsFailed()
            }
            val methodsJob = launch {
                if (paymentMethods.refresh(familyId) is PaymentMethodResult.Failure) markCatalogsFailed()
            }
            categoriesJob.join()
            methodsJob.join()
            refreshState.update { it.copy(isLoadingCatalogs = false) }
        }
    }

    private fun markCatalogsFailed() = refreshState.update { it.copy(catalogsFailed = true) }

    private fun initialState() = stateOf(selection.value, ReportsContentState.Loading)

    private fun stateOf(selected: Selection, content: ReportsContentState) = ReportsUiState(
        month = selected.month,
        canGoNext = canGoNext(selected.month),
        isCurrentMonth = selected.month == dates.currentMonth(),
        type = selected.type,
        grouping = selected.grouping,
        content = content,
    )

    private fun buildState(
        data: MonthData,
        catalogs: Catalogs,
        selected: Selection,
        refresh: RefreshState,
    ): ReportsUiState {
        // Al cambiar de mes el flujo del anterior puede emitir una vez más: no se mezclan.
        val content = if (data.month != selected.month) {
            ReportsContentState.Loading
        } else {
            buildContent(data.data, catalogs, selected, refresh)
        }
        return stateOf(selected, content)
    }

    private fun buildContent(
        data: MovementsData,
        catalogs: Catalogs,
        selected: Selection,
        refresh: RefreshState,
    ): ReportsContentState {
        val month = selected.month
        val rows = data.movements ?: return when {
            month in refresh.inFlight || month !in refresh.results -> ReportsContentState.Loading
            refresh.results.getValue(month) is MovementResult.Failure -> ReportsContentState.Error
            else -> ReportsContentState.Loading
        }
        // Sin categorías ni medios de pago no se puede agrupar ni nombrar.
        val categoryList = catalogs.categories.categories
        val methodList = catalogs.paymentMethods.paymentMethods
        if (categoryList == null || methodList == null) {
            return if (refresh.catalogsFailed && !refresh.isLoadingCatalogs) {
                ReportsContentState.Error
            } else {
                ReportsContentState.Loading
            }
        }
        val result = ReportCalculator.report(
            month = month,
            movements = rows,
            comparedMonth = month.minusMonths(1),
            comparedMovements = null,
            query = ReportQuery(selected.type, selected.grouping),
            catalog = ReportCatalog(categoryList, methodList),
            today = dates.today(),
            familyCurrency = currency,
        )
        return when (result) {
            is ReportResult.Valid ->
                ReportsContentState.Content(result.report, data.isStale, isRefreshing = month in refresh.inFlight)
            ReportResult.MixedCurrencies, ReportResult.UnknownCurrency -> ReportsContentState.Error
        }
    }

    private data class Selection(
        val month: YearMonth,
        val type: MovementType = MovementType.EXPENSE,
        val grouping: ReportGrouping = ReportGrouping.CATEGORY,
    )

    private data class MonthData(val month: YearMonth, val data: MovementsData)

    private data class Catalogs(val categories: CategoriesData, val paymentMethods: PaymentMethodsData)

    private data class RefreshState(
        val inFlight: Set<YearMonth> = emptySet(),
        val results: Map<YearMonth, MovementResult<Unit>> = emptyMap(),
        val isLoadingCatalogs: Boolean = false,
        val catalogsFailed: Boolean = false,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAX_PARALLEL_DOWNLOADS = 3
    }
}
