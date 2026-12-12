package com.rocioplata.familyfinaiapp.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.assistant.HighlightsCalculator
import com.rocioplata.familyfinaiapp.domain.assistant.HighlightsInput
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * «Lo destacado del mes» de una familia (RF-01 a RF-04 de la 018): combina los movimientos del mes en curso y del
 * anterior, los presupuestos del mes y las categorías de sus repositorios (también desde la copia local) y calcula los
 * hallazgos con [HighlightsCalculator] fuera del hilo principal. No llama a la IA ni toca la cuota (CA-07). Hoy se
 * vuelve a leer en [onStart], así que el mes cambia al volver a la app otro día. Su clave incluye la sesión, la
 * familia, las veces que cambió la familia activa y la moneda.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HighlightsViewModel(
    private val movements: MovementsRepository,
    private val categories: CategoriesRepository,
    private val budgets: BudgetsRepository,
    private val familyId: String,
    /** Moneda de la familia; solo se usa en un mes sin movimientos. */
    private val currency: String?,
    private val dates: MovementDates,
    connectivity: ConnectivityObserver,
    /** El backend dijo que el usuario ya no puede operar en esta familia: que la pantalla la reevalúe. */
    private val onInsufficientRole: () -> Unit = {},
    calculationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val today = MutableStateFlow(dates.today())
    private val failedMonths = MutableStateFlow(emptySet<YearMonth>())
    private val refreshJobs = mutableMapOf<String, Job>()

    // El mes de hoy y el anterior; `flatMapLatest` evita mezclar datos de dos meses al cambiar de mes.
    private val sources = today.flatMapLatest { day ->
        val month = YearMonth.from(day)
        combine(
            movements.movements(familyId, month),
            movements.movements(familyId, month.minusMonths(1)),
            budgets.budgets(familyId, month),
            categories.categories(familyId),
            failedMonths,
        ) { current, previous, monthBudgets, categoryData, failed ->
            Sources(day, current, previous, monthBudgets, categoryData, month in failed)
        }
    }

    val uiState: StateFlow<HighlightsUiState> = sources.map(::stateOf)
        .flowOn(calculationDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), HighlightsUiState.Loading)

    init {
        refreshAll()
        viewModelScope.launch {
            connectivity.isOnline.drop(1).filter { it }.collect { refreshAll() }
        }
    }

    /** Al volver a primer plano: vuelve a leer hoy (puede haber cambiado de mes) y refresca. */
    fun onStart() {
        today.value = dates.today()
        refreshAll()
    }

    private fun refreshAll() {
        val month = YearMonth.from(today.value)
        refreshMovements(month)
        refreshMovements(month.minusMonths(1))
        launchOnce("budgets-$month") { budgets.refresh(familyId, month) }
        launchOnce("categories") { categories.refresh(familyId) }
    }

    private fun refreshMovements(month: YearMonth) = launchOnce("movements-$month") {
        val result = movements.refresh(familyId, month)
        failedMonths.update { if (result is MovementResult.Failure) it + month else it - month }
        if ((result as? MovementResult.Failure)?.failure == MovementFailure.NotAllowed) onInsufficientRole()
    }

    // Un fallo de refresco no vacía lo que ya hay: la copia local sigue mandando. Una carga en curso no se repite.
    private fun launchOnce(key: String, block: suspend () -> Unit) {
        if (refreshJobs[key]?.isActive == true) return
        refreshJobs[key] = viewModelScope.launch { block() }
    }

    private fun stateOf(origin: Sources): HighlightsUiState {
        val current = origin.current.movements ?: return if (origin.currentFailed) {
            HighlightsUiState.Unavailable
        } else {
            HighlightsUiState.Loading
        }
        val items = HighlightsCalculator.highlights(
            HighlightsInput(
                current = current,
                previous = origin.previous.movements,
                budgets = origin.budgets.budgets,
                categories = origin.categories.categories.orEmpty(),
                familyCurrency = currency,
                today = origin.today,
            ),
        )
        val stale = origin.current.isStale
        return if (items.isEmpty()) HighlightsUiState.Empty(stale) else HighlightsUiState.Content(items, stale)
    }

    private data class Sources(
        val today: LocalDate,
        val current: MovementsData,
        val previous: MovementsData,
        val budgets: BudgetsData,
        val categories: CategoriesData,
        val currentFailed: Boolean,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
