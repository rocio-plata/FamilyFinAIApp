package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetCalculator
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetMonths
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetOverviewResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.CategoryResult
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * Estado de la pestaña «Presupuestos» de una familia (RF-01, RF-07, RF-08, RF-10 a RF-12): mes mostrado,
 * independiente del de Movimientos y del dashboard, y el resumen calculado con los presupuestos, los movimientos y
 * las categorías de los repositorios, así que registrar, editar o eliminar un gasto se refleja solo. El mes vive aquí
 * y sobrevive a recrear la pantalla y a cambiar de pestaña; no se guarda nada al terminar el proceso.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(
    private val budgets: BudgetsRepository,
    private val movements: MovementsRepository,
    private val categories: CategoriesRepository,
    private val familyId: String,
    /** Moneda de la familia; sin ella no se puede cambiar nada. */
    currency: String?,
    private val dates: MovementDates,
    connectivity: ConnectivityObserver,
    /** El backend dijo que el usuario ya no puede operar en esta familia: que la pantalla la reevalúe. */
    private val onInsufficientRole: () -> Unit = {},
) : ViewModel() {
    private val currency = currency?.takeIf(Money::isKnown)
    private val month = MutableStateFlow(dates.currentMonth())

    // Se vuelve a leer al refrescar y al navegar: la app puede seguir abierta al cambiar de mes.
    private val currentMonth = MutableStateFlow(dates.currentMonth())
    private val refreshState = MutableStateFlow(RefreshState())
    private val refreshJobs = mutableMapOf<YearMonth, Job>()

    // El mes mostrado y los presupuestos del anterior (para ofrecer copiarlos). `flatMapLatest` no mezcla dos meses.
    private val monthData = month.flatMapLatest { shown ->
        combine(
            budgets.budgets(familyId, shown),
            budgets.budgets(familyId, shown.minusMonths(1)),
            movements.movements(familyId, shown),
        ) { current, previous, spending -> MonthData(shown, current, previous, spending) }
    }

    val uiState: StateFlow<BudgetsUiState> = combine(
        monthData,
        categories.categories(familyId),
        month,
        currentMonth,
        refreshState,
    ) { data, categoryData, shown, current, refresh -> buildState(data, categoryData, shown, current, refresh) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialState())

    init {
        refreshAll()
        viewModelScope.launch {
            connectivity.isOnline.drop(1).filter { it }.collect { refreshAll() }
        }
    }

    /** Al volver a primer plano. Ignorado para lo que ya tiene una carga en curso. */
    fun onStart() = refreshAll()

    fun retry() = refreshAll()

    fun previousMonth() = showMonth(month.value.minusMonths(1))

    /** Ignorado en el último mes que se puede preparar (RF-08). */
    fun nextMonth() {
        if (!BudgetMonths.canGoNext(month.value, dates.currentMonth())) return
        showMonth(month.value.plusMonths(1))
    }

    fun goToCurrentMonth() {
        val current = dates.currentMonth()
        currentMonth.value = current
        if (month.value != current) showMonth(current)
    }

    private fun showMonth(shown: YearMonth) {
        currentMonth.value = dates.currentMonth()
        month.value = shown
        refreshMonths(shown)
    }

    private fun refreshAll() {
        currentMonth.value = dates.currentMonth()
        refreshMonths(month.value)
        viewModelScope.launch {
            val result = categories.refresh(familyId)
            refreshState.update { it.copy(categoriesFailed = result is CategoryResult.Failure) }
        }
    }

    private fun refreshMonths(shown: YearMonth) {
        refreshMonth(shown)
        // Los presupuestos del anterior solo hacen falta para copiarlos a un mes editable; su fallo no se muestra.
        if (BudgetMonths.isEditable(shown, dates.currentMonth())) {
            viewModelScope.launch { budgets.refresh(familyId, shown.minusMonths(1)) }
        }
    }

    private fun refreshMonth(target: YearMonth) {
        if (refreshJobs[target]?.isActive == true) return
        refreshJobs[target] = viewModelScope.launch {
            refreshState.update { it.copy(inFlight = it.inFlight + target, failed = it.failed - target) }
            try {
                coroutineScope {
                    val limits = async { budgets.refresh(familyId, target) }
                    val spending = async { movements.refresh(familyId, target) }
                    val limitsFailure = (limits.await() as? BudgetResult.Failure)?.failure
                    val spendingFailure = (spending.await() as? MovementResult.Failure)?.failure
                    if (limitsFailure != null || spendingFailure != null) {
                        refreshState.update { it.copy(failed = it.failed + target) }
                    }
                    if (limitsFailure == BudgetFailure.NotAllowed || spendingFailure == MovementFailure.NotAllowed) {
                        onInsufficientRole()
                    }
                }
            } finally {
                refreshState.update { it.copy(inFlight = it.inFlight - target) }
            }
        }
    }

    private fun initialState(): BudgetsUiState {
        val current = dates.currentMonth()
        return state(month.value, current, BudgetsContentState.Loading)
    }

    private fun state(shown: YearMonth, current: YearMonth, content: BudgetsContentState) = BudgetsUiState(
        month = shown,
        canGoNext = BudgetMonths.canGoNext(shown, current),
        isCurrentMonth = shown == current,
        isPast = shown.isBefore(current),
        content = content,
    )

    private fun buildState(
        data: MonthData,
        categoryData: CategoriesData,
        shown: YearMonth,
        current: YearMonth,
        refresh: RefreshState,
    ): BudgetsUiState {
        // Al cambiar de mes el flujo del anterior puede emitir una vez más: no se mezclan.
        val content = if (data.month != shown) {
            BudgetsContentState.Loading
        } else {
            buildContent(data, categoryData, current, refresh)
        }
        return state(shown, current, content)
    }

    private fun buildContent(
        data: MonthData,
        categoryData: CategoriesData,
        current: YearMonth,
        refresh: RefreshState,
    ): BudgetsContentState {
        val limits = data.current.budgets
        val spending = data.spending.movements
        val list = categoryData.categories
        if (limits == null || spending == null || list == null) {
            val monthFailed = (limits == null || spending == null) && data.month in refresh.failed
            val categoriesFailed = list == null && refresh.categoriesFailed
            return if (monthFailed || categoriesFailed) BudgetsContentState.Error else BudgetsContentState.Loading
        }
        val overview = when (val result = BudgetCalculator.overview(limits, spending, list, currency)) {
            is BudgetOverviewResult.Valid -> result.overview
            BudgetOverviewResult.MixedCurrencies, BudgetOverviewResult.UnknownCurrency -> return BudgetsContentState.Error
        }
        val canEdit = currency != null && BudgetMonths.isEditable(data.month, current)
        return BudgetsContentState.Content(
            overview = overview,
            isStale = data.current.isStale || data.spending.isStale,
            isRefreshing = data.month in refresh.inFlight,
            hasActiveExpenseCategories = list.any {
                it.type == CategoryType.EXPENSE && it.status == CategoryStatus.ACTIVE
            },
            canEdit = canEdit,
            canCopyPrevious = canEdit && limits.isEmpty() && !data.previous.budgets.isNullOrEmpty(),
        )
    }

    private data class MonthData(
        val month: YearMonth,
        val current: BudgetsData,
        val previous: BudgetsData,
        val spending: MovementsData,
    )

    private data class RefreshState(
        val inFlight: Set<YearMonth> = emptySet(),
        /** Meses cuyo último refresco falló. */
        val failed: Set<YearMonth> = emptySet(),
        val categoriesFailed: Boolean = false,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
