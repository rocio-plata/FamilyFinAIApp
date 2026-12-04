package com.rocioplata.familyfinaiapp.ui.reports

import androidx.compose.foundation.lazy.LazyListState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.CategoryResult
import com.rocioplata.familyfinaiapp.domain.members.FamilyMember
import com.rocioplata.familyfinaiapp.domain.members.FamilyMembersRepository
import com.rocioplata.familyfinaiapp.domain.money.sum
import com.rocioplata.familyfinaiapp.domain.movements.Movement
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
import com.rocioplata.familyfinaiapp.domain.reports.ReportFilterOptions
import com.rocioplata.familyfinaiapp.domain.reports.ReportFilters
import com.rocioplata.familyfinaiapp.domain.reports.ReportGroup
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import com.rocioplata.familyfinaiapp.domain.reports.ReportQuery
import com.rocioplata.familyfinaiapp.domain.reports.ReportResult
import com.rocioplata.familyfinaiapp.domain.reports.existingIn
import com.rocioplata.familyfinaiapp.domain.reports.reportFilterOptions
import com.rocioplata.familyfinaiapp.ui.movements.dayGroupsOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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
 * Estado de «Reportes» de una familia (RF-01 a RF-07): mes, mes comparado, rango del gráfico, tipo, agrupación, filtros y el monto abierto, y el desglose calculado con los
 * movimientos y catálogos de los repositorios, sin llamadas ni caché propias. La selección vive aquí: sobrevive a
 * girar la pantalla y a cambiar de pestaña. Se crea con una clave que incluye la sesión, la familia, las veces que
 * cambió la familia activa y la moneda.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModel(
    private val movements: MovementsRepository,
    private val categories: CategoriesRepository,
    private val paymentMethods: PaymentMethodsRepository,
    private val members: FamilyMembersRepository,
    private val familyId: String,
    /** Moneda de la familia; solo se usa para el total de un mes sin movimientos. */
    private val currency: String?,
    /** Usuario de la sesión, para marcar «Tú» en la lista de un monto. */
    private val currentUserId: String?,
    private val dates: MovementDates,
    connectivity: ConnectivityObserver,
    /** El backend dijo que el usuario ya no puede operar en esta familia: que la pantalla la reevalúe. */
    private val onInsufficientRole: () -> Unit = {},
) : ViewModel() {
    private val selection = MutableStateFlow(Selection(dates.currentMonth()))

    // La posición de las dos listas vive aquí: abrir un detalle saca la pantalla de la composición.
    val reportListState = LazyListState()
    var amountListState = LazyListState()
        private set
    private val refreshState = MutableStateFlow(RefreshState())
    private val monthJobs = mutableMapOf<YearMonth, Job>()
    private var catalogsJob: Job? = null

    // Como mucho tres meses descargándose a la vez: los demás esperan turno.
    private val downloads = Semaphore(MAX_PARALLEL_DOWNLOADS)

    // Los movimientos de todos los meses a la vista: el elegido, el comparado y los del gráfico.
    private val monthData = selection.map { it.shownMonths }.distinctUntilChanged().flatMapLatest { months ->
        combine(months.map { month -> movements.movements(familyId, month).map { month to it } }) { it.toMap() }
    }

    private val catalogs = combine(
        categories.categories(familyId),
        paymentMethods.paymentMethods(familyId),
        members.members(familyId),
    ) { categoryData, methodData, memberData -> Catalogs(categoryData, methodData, memberData.members) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Catalogs(CategoriesData(), PaymentMethodsData(), null))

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

    fun previousComparedMonth() {
        val selected = selection.value
        // El mes elegido se salta: no se compara consigo mismo.
        val previous = selected.comparedMonth.minusMonths(1)
        compareWith(if (previous == selected.month) previous.minusMonths(1) else previous)
    }

    /** Ignorado si no queda ningún mes no futuro distinto del elegido. */
    fun nextComparedMonth() {
        nextComparable(selection.value)?.let(::compareWith)
    }

    private fun nextComparable(selected: Selection): YearMonth? {
        val next = selected.comparedMonth.plusMonths(1)
        val candidate = if (next == selected.month) next.plusMonths(1) else next
        return candidate.takeUnless { it.isAfter(dates.currentMonth()) }
    }

    // Elegir el anterior al mostrado es volver a seguirlo.
    private fun compareWith(month: YearMonth) {
        selection.update { it.copy(comparedChoice = month.takeUnless { chosen -> chosen == it.month.minusMonths(1) }) }
        refreshMonth(month)
    }

    /** Categorías y etiquetas dependen del tipo: al cambiarlo se quitan; el medio de pago se conserva. */
    fun selectType(type: MovementType) = selection.update {
        if (it.type == type) {
            it
        } else {
            it.copy(type = type, filters = ReportFilters(paymentMethodIds = it.filters.paymentMethodIds))
        }
    }

    fun selectGrouping(grouping: ReportGrouping) = selection.update { it.copy(grouping = grouping) }

    fun selectTrendRange(range: TrendRange) {
        if (selection.value.trendRange == range) return
        selection.update { it.copy(trendRange = range) }
        refreshShownMonths()
    }

    /** Tocar el total ([group] nulo) o un grupo: se listan sus movimientos desde el principio (RF-05). */
    fun openAmount(group: ReportGroup?) {
        amountListState = LazyListState()
        selection.update { it.copy(openAmount = OpenAmount(group)) }
    }

    fun closeAmount() = selection.update { it.copy(openAmount = null) }

    fun openFilters() = selection.update { it.copy(isFilterSheetOpen = true) }

    fun closeFilters() = selection.update { it.copy(isFilterSheetOpen = false) }

    fun clearFilters() = selection.update { it.copy(filters = ReportFilters()) }

    /** Al elegir categorías, las etiquetas elegidas de otras dejan de estarlo. */
    fun toggleCategory(categoryId: String) {
        val categoryList = catalogs.value.categories.categories.orEmpty()
        updateFilters { filters ->
            val chosen = filters.categoryIds.toggle(categoryId)
            val allowed = categoryList.filter { it.id in chosen }.flatMap { it.tags }.mapTo(mutableSetOf()) { it.id }
            val tags = if (chosen.isEmpty()) {
                filters.tagIds
            } else {
                filters.tagIds.filterTo(mutableSetOf()) { it == null || it in allowed }
            }
            filters.copy(categoryIds = chosen, tagIds = tags)
        }
    }

    /** `null` es «Sin etiqueta». */
    fun toggleTag(tagId: String?) = updateFilters { it.copy(tagIds = it.tagIds.toggle(tagId)) }

    /** `null` es «Sin medio de pago». */
    fun togglePaymentMethod(paymentMethodId: String?) =
        updateFilters { it.copy(paymentMethodIds = it.paymentMethodIds.toggle(paymentMethodId)) }

    private fun updateFilters(change: (ReportFilters) -> ReportFilters) =
        selection.update { it.copy(filters = change(it.filters)) }

    private fun <T> Set<T>.toggle(value: T): Set<T> = if (value in this) this - value else this + value

    private fun showMonth(month: YearMonth) {
        if (selection.value.month == month) return
        // Si se llega al mes que se había elegido para comparar, la comparación vuelve a seguir al anterior.
        selection.update {
            val choice = it.comparedChoice?.takeUnless { chosen -> chosen == month || chosen == month.minusMonths(1) }
            it.copy(month = month, comparedChoice = choice)
        }
        refreshShownMonths()
    }

    private fun canGoNext(month: YearMonth) = month.isBefore(dates.currentMonth())

    private fun refreshAll() {
        refreshShownMonths()
        refreshCatalogs()
    }

    // En orden: el elegido y el comparado se descargan antes que el resto del gráfico.
    private fun refreshShownMonths() = selection.value.shownMonths.forEach(::refreshMonth)

    private fun refreshMonth(month: YearMonth) {
        if (monthJobs[month]?.isActive == true) return
        // Se marca antes de lanzar la corrutina: un mes esperando turno ya cuenta como cargando.
        refreshState.update { it.copy(inFlight = it.inFlight + month) }
        monthJobs[month] = viewModelScope.launch {
            try {
                val result = downloads.withPermit { movements.refresh(familyId, month) }
                refreshState.update { it.copy(results = it.results + (month to result)) }
                // Todos los meses se rechazan a la vez: basta con avisar por el elegido.
                val rejected = (result as? MovementResult.Failure)?.failure == MovementFailure.NotAllowed
                if (rejected && month == selection.value.month) onInsufficientRole()
            } finally {
                refreshState.update { it.copy(inFlight = it.inFlight - month) }
            }
        }
    }

    private fun refreshCatalogs() {
        if (catalogsJob?.isActive == true) return
        refreshState.update { it.copy(catalogsFailed = false, isLoadingCatalogs = true) }
        // Los miembros solo dicen quién registró cada movimiento: su fallo no impide ver el reporte.
        viewModelScope.launch { members.refresh(familyId) }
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

    private fun stateOf(
        selected: Selection,
        content: ReportsContentState,
        filterOptions: ReportFilterOptions = ReportFilterOptions(),
        amountList: ReportAmountList? = null,
    ) = ReportsUiState(
        month = selected.month,
        canGoNext = canGoNext(selected.month),
        isCurrentMonth = selected.month == dates.currentMonth(),
        comparedMonth = selected.comparedMonth,
        canGoNextCompared = nextComparable(selected) != null,
        type = selected.type,
        grouping = selected.grouping,
        content = content,
        filterOptions = filterOptions,
        isFilterSheetOpen = selected.isFilterSheetOpen,
        trendRange = selected.trendRange,
        amountList = amountList,
    )

    private fun buildState(
        byMonth: Map<YearMonth, MovementsData>,
        catalogs: Catalogs,
        selected: Selection,
        refresh: RefreshState,
    ): ReportsUiState {
        // Al cambiar de meses puede llegar una vez más lo anterior: solo se usa lo de cada mes pedido.
        val data = byMonth[selected.month]
        val rows = data?.movements.orEmpty()
        val categoryList = catalogs.categories.categories
        val methodList = catalogs.paymentMethods.paymentMethods
        val catalog = if (categoryList != null && methodList != null) ReportCatalog(categoryList, methodList) else null
        // Lo eliminado de los catálogos deja de filtrar.
        val filters = catalog?.let { selected.filters.existingIn(it) } ?: selected.filters
        val content = if (data == null) {
            ReportsContentState.Loading
        } else {
            buildContent(byMonth, data, catalog, selected, filters, refresh)
        }
        val visibleRows = selected.shownMonths.flatMap { byMonth[it]?.movements.orEmpty() }
        val options = catalog?.let { reportFilterOptions(selected.type, filters, it, visibleRows) } ?: ReportFilterOptions()
        val open = selected.openAmount
        val amountList = if (open != null && catalog != null && content is ReportsContentState.Content) {
            amountListOf(open, content, rows, catalog, ReportQuery(selected.type, selected.grouping, filters), catalogs.members)
        } else {
            null
        }
        return stateOf(selected, content, options, amountList)
    }

    private fun amountListOf(
        open: OpenAmount,
        content: ReportsContentState.Content,
        rows: List<Movement>,
        catalog: ReportCatalog,
        query: ReportQuery,
        memberList: List<FamilyMember>?,
    ): ReportAmountList {
        val currency = content.report.total.currency
        val listed = ReportCalculator.movementsOf(rows, query, catalog, open.group?.key)
        return ReportAmountList(
            // El grupo vigente, por si cambió su nombre; si se quedó sin montos, el que se tocó.
            group = open.group?.let { tapped -> content.report.groups.firstOrNull { it.key == tapped.key } ?: tapped },
            total = listed.map { it.amount }.sum(currency),
            days = dayGroupsOf(
                listed,
                catalog.categories.associateBy { it.id },
                catalog.paymentMethods.associateBy { it.id },
                memberList,
                currentUserId,
                currency,
            ),
        )
    }

    private fun buildContent(
        byMonth: Map<YearMonth, MovementsData>,
        data: MovementsData,
        catalog: ReportCatalog?,
        selected: Selection,
        filters: ReportFilters,
        refresh: RefreshState,
    ): ReportsContentState {
        val month = selected.month
        val rows = data.movements ?: return when {
            month in refresh.inFlight || month !in refresh.results -> ReportsContentState.Loading
            refresh.results.getValue(month) is MovementResult.Failure -> ReportsContentState.Error
            else -> ReportsContentState.Loading
        }
        // Sin categorías ni medios de pago no se puede agrupar ni nombrar.
        if (catalog == null) {
            return if (refresh.catalogsFailed && !refresh.isLoadingCatalogs) {
                ReportsContentState.Error
            } else {
                ReportsContentState.Loading
            }
        }
        val comparedData = byMonth[selected.comparedMonth] ?: MovementsData()
        val query = ReportQuery(selected.type, selected.grouping, filters)
        val result = ReportCalculator.report(
            month = month,
            movements = rows,
            comparedMonth = selected.comparedMonth,
            comparedMovements = comparedData.movements,
            query = query,
            catalog = catalog,
            today = dates.today(),
            familyCurrency = currency,
        )
        return when (result) {
            is ReportResult.Valid -> ReportsContentState.Content(
                report = result.report,
                isStale = selected.shownMonths.any { byMonth[it]?.isStale == true },
                isRefreshing = month in refresh.inFlight,
                isComparisonLoading = comparedData.movements == null && isPending(selected.comparedMonth, refresh),
                trend = trendOf(byMonth, selected, query, result.report.total.currency, refresh),
            )
            ReportResult.MixedCurrencies, ReportResult.UnknownCurrency -> ReportsContentState.Error
        }
    }

    private fun trendOf(
        byMonth: Map<YearMonth, MovementsData>,
        selected: Selection,
        query: ReportQuery,
        currency: String,
        refresh: RefreshState,
    ): ReportTrend {
        val months = selected.trendMonths
        val movementsByMonth = months.associateWith { byMonth[it]?.movements }
        return ReportTrend(
            points = ReportCalculator.trend(months, movementsByMonth, query, currency, dates.today()),
            loadingMonths = months.filterTo(mutableSetOf()) { movementsByMonth[it] == null && isPending(it, refresh) },
        )
    }

    // Sin datos todavía: sigue pendiente salvo que su descarga haya terminado con un fallo.
    private fun isPending(month: YearMonth, refresh: RefreshState) =
        month in refresh.inFlight || refresh.results[month] !is MovementResult.Failure

    private data class Selection(
        val month: YearMonth,
        val type: MovementType = MovementType.EXPENSE,
        val grouping: ReportGrouping = ReportGrouping.CATEGORY,
        val filters: ReportFilters = ReportFilters(),
        val isFilterSheetOpen: Boolean = false,
        val openAmount: OpenAmount? = null,
        /** Nulo mientras la comparación sigue al mes anterior del elegido. */
        val comparedChoice: YearMonth? = null,
        val trendRange: TrendRange = TrendRange.SIX,
    ) {
        val comparedMonth: YearMonth get() = comparedChoice ?: month.minusMonths(1)

        /** Los del gráfico, del más antiguo al elegido. */
        val trendMonths: List<YearMonth> get() = (trendRange.months - 1 downTo 0).map { month.minusMonths(it.toLong()) }

        /** Todos los que hacen falta, en orden de descarga: elegido, comparado y el resto del más reciente al más antiguo. */
        val shownMonths: List<YearMonth> get() = (listOf(month, comparedMonth) + trendMonths.asReversed()).distinct()
    }

    private data class OpenAmount(val group: ReportGroup?)

    private data class Catalogs(
        val categories: CategoriesData,
        val paymentMethods: PaymentMethodsData,
        val members: List<FamilyMember>?,
    )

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
