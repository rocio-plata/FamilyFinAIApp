package com.rocioplata.familyfinaiapp.ui.ai

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.proposals.DismissedProposals
import com.rocioplata.familyfinaiapp.domain.proposals.ProposalDismissalsRepository
import com.rocioplata.familyfinaiapp.domain.proposals.ProposalsCalculator
import com.rocioplata.familyfinaiapp.domain.proposals.ProposalsInput
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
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
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate
import java.time.YearMonth

/**
 * «Propuestas» de la pestaña «IA» (RF-01 a RF-06 de la 019): combina los movimientos del mes en curso y de los 3
 * anteriores, los presupuestos del mes y del siguiente, las categorías y los descartes, y calcula con
 * [ProposalsCalculator] fuera del hilo principal. No llama a la IA ni toca la cuota (RF-17). Hoy se vuelve a leer en
 * [onStart]. Su clave incluye la sesión, la familia, las veces que cambió la familia activa y la moneda.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProposalsViewModel(
    private val movements: MovementsRepository,
    private val categories: CategoriesRepository,
    private val budgets: BudgetsRepository,
    private val dismissals: ProposalDismissalsRepository,
    private val familyId: String,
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
    private val downloads = Semaphore(MAX_PARALLEL_DOWNLOADS)

    // `flatMapLatest` evita mezclar datos de dos días distintos al cambiar de mes.
    private val sources = today.flatMapLatest { day ->
        val month = YearMonth.from(day)
        val monthsData: Flow<List<MovementsData>> = combine(monthsOf(month).map { movements.movements(familyId, it) }) { it.toList() }
        combine(
            monthsData,
            budgets.budgets(familyId, month),
            budgets.budgets(familyId, month.plusMonths(1)),
            combine(categories.categories(familyId), dismissals.dismissed(familyId), ::Pair),
            failedMonths,
        ) { months, current, next, (categoryData, dismissed), failed ->
            Sources(day, months, current, next, categoryData, dismissed, monthsOf(month).any { it in failed })
        }
    }

    val uiState: StateFlow<ProposalsUiState> = sources.map(::stateOf)
        .flowOn(calculationDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ProposalsUiState.Loading)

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

    /** Quita la propuesta y la recuerda como descartada (RF-05); desaparece cuando el almacén la refleja. */
    fun dismiss(key: String) {
        viewModelScope.launch { dismissals.dismiss(familyId, key) }
    }

    private fun refreshAll() {
        val month = YearMonth.from(today.value)
        monthsOf(month).forEach(::refreshMovements)
        launchOnce("budgets-$month") { budgets.refresh(familyId, month) }
        launchOnce("budgets-${month.plusMonths(1)}") { budgets.refresh(familyId, month.plusMonths(1)) }
        launchOnce("categories") { categories.refresh(familyId) }
    }

    private fun refreshMovements(month: YearMonth) = launchOnce("movements-$month") {
        val result = downloads.withPermit { movements.refresh(familyId, month) }
        failedMonths.update { if (result is MovementResult.Failure) it + month else it - month }
        if ((result as? MovementResult.Failure)?.failure == MovementFailure.NotAllowed) onInsufficientRole()
    }

    // Un fallo de refresco no vacía lo que ya hay: la copia local sigue mandando. Una carga en curso no se repite.
    private fun launchOnce(key: String, block: suspend () -> Unit) {
        if (refreshJobs[key]?.isActive == true) return
        refreshJobs[key] = viewModelScope.launch { block() }
    }

    private fun stateOf(origin: Sources): ProposalsUiState {
        val months = origin.months.map { it.movements }
        if (months.any { it == null }) {
            return if (origin.anyFailed) ProposalsUiState.Unavailable else ProposalsUiState.Loading
        }
        val loaded = months.map { requireNotNull(it) }
        val items = ProposalsCalculator.proposals(
            ProposalsInput(
                today = origin.today,
                current = loaded.first(),
                previous = loaded.drop(1),
                currentBudgets = origin.currentBudgets.budgets,
                nextBudgets = origin.nextBudgets.budgets,
                categories = origin.categories.categories.orEmpty(),
                familyCurrency = currency,
                dismissed = origin.dismissed,
            ),
        )
        val stale = origin.months.any { it.isStale }
        return if (items.isEmpty()) ProposalsUiState.Empty(stale) else ProposalsUiState.Content(items, stale)
    }

    private data class Sources(
        val today: LocalDate,
        /** El mes en curso y luego los 3 anteriores, del más reciente al más antiguo. */
        val months: List<MovementsData>,
        val currentBudgets: BudgetsData,
        val nextBudgets: BudgetsData,
        val categories: CategoriesData,
        val dismissed: DismissedProposals,
        val anyFailed: Boolean,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
        const val MAX_PARALLEL_DOWNLOADS = 3

        fun monthsOf(month: YearMonth): List<YearMonth> =
            (0L..ProposalsCalculator.PREVIOUS_MONTHS).map { month.minusMonths(it) }
    }
}
