package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetCalculator
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetMonths
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetOverviewResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryResult
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.MoneyInput
import com.rocioplata.familyfinaiapp.domain.movements.FieldValidation
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementValidation
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import kotlinx.coroutines.CancellationException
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
 *
 * También el diálogo para crear, cambiar y quitar (RF-02, RF-03, RF-05) y la copia del mes anterior (RF-04), con una
 * sola operación a la vez. Las reglas de mes se vuelven a comprobar al guardar, porque el backend no las impone (RF-11).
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
    /** El backend rechazó la moneda: que se vuelva a consultar la de la familia. */
    private val onCurrencyMismatch: () -> Unit = {},
) : ViewModel() {
    private val currency = currency?.takeIf(Money::isKnown)
    private val month = MutableStateFlow(dates.currentMonth())

    // Se vuelve a leer al refrescar y al navegar: la app puede seguir abierta al cambiar de mes.
    private val currentMonth = MutableStateFlow(dates.currentMonth())
    private val refreshState = MutableStateFlow(RefreshState())
    private val refreshJobs = mutableMapOf<YearMonth, Job>()
    private val form = MutableStateFlow<BudgetFormState?>(null)
    private val notice = MutableStateFlow<BudgetsNotice?>(null)
    private val copying = MutableStateFlow(false)

    // El mes mostrado y los presupuestos del anterior (para ofrecer copiarlos). `flatMapLatest` no mezcla dos meses.
    private val monthData = month.flatMapLatest { shown ->
        combine(
            budgets.budgets(familyId, shown),
            budgets.budgets(familyId, shown.minusMonths(1)),
            movements.movements(familyId, shown),
        ) { current, previous, spending -> MonthData(shown, current, previous, spending) }
    }

    private val categoryData = categories.categories(familyId)

    private val listState = combine(
        monthData,
        categoryData,
        month,
        currentMonth,
        refreshState,
    ) { data, categoriesNow, shown, current, refresh -> buildState(data, categoriesNow, shown, current, refresh) }

    // Lo que se puede elegir en el diálogo depende de los presupuestos de su mes, que es el mostrado.
    val uiState: StateFlow<BudgetsUiState> = combine(
        listState,
        form,
        notice,
        categoryData,
        copying,
    ) { list, open, pending, data, isCopying ->
        list.copy(
            form = open?.let { formUiState(it, list.content, data.categories.orEmpty()) },
            notice = pending,
            isCopying = isCopying,
        )
    }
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

    /** «Nuevo presupuesto» (RF-02). Ignorado si en el mes no se puede crear o no quedan categorías. */
    fun openCreate() {
        val state = editableContent() ?: return
        if (state.availableCategories.isEmpty()) return
        openForm(BudgetFormTarget.Create, categoryId = null, amountText = "")
    }

    /** Tocar un presupuesto de un mes editable (RF-03, RF-05). */
    fun openChange(budget: Budget) {
        if (editableContent() == null || budget.month != month.value) return
        val currency = currency ?: return
        val digits = Money.fractionDigitsOf(currency)
        // Un monto guardado en otra moneda no se convierte: el campo empieza vacío.
        val text = if (budget.limit.currency == currency) MoneyInput.format(budget.limit.amountMinor, digits) else ""
        openForm(BudgetFormTarget.Change(budget), budget.categoryId, text)
    }

    fun onCategorySelected(categoryId: String) =
        editForm { it.copy(categoryId = categoryId, categoryMissing = false, failure = null) }

    /** Un solo monto: aquí no hay sumas ni restas. */
    fun onAmountChange(text: String) = editForm {
        val digits = Money.fractionDigitsOf(it.currency)
        val single = text.filter { c -> c.isDigit() || c == ',' || c == '.' }
        it.copy(amountText = MoneyInput.filter(single, digits), amountError = null, failure = null)
    }

    /** Atrás, tocar fuera o «Cancelar»: con cambios sin guardar se confirma el descarte. */
    fun requestCloseForm() {
        val open = form.value ?: return
        if (open.isBusy) return
        if (hasChanges(open)) form.value = open.copy(confirmingDiscard = true) else form.value = null
    }

    fun confirmDiscard() {
        if (form.value?.isBusy == false) form.value = null
    }

    fun dismissDiscard() = form.update { it?.copy(confirmingDiscard = false) }

    fun save() {
        val open = form.value ?: return
        if (open.isBusy) return
        if (closeIfMonthIsPast(open)) return
        val digits = Money.fractionDigitsOf(open.currency)
        val amount = MovementValidation.validateAmount(MoneyInput.evaluate(open.amountText, digits))
        val categoryId = open.categoryId
        if (amount !is FieldValidation.Valid || categoryId == null) {
            form.value = open.copy(
                categoryMissing = categoryId == null,
                amountError = (amount as? FieldValidation.Invalid)?.error,
                failure = null,
            )
            return
        }
        val limit = Money(amount.value, open.currency)
        val target = open.target
        // Sin cambios no hay nada que enviar.
        if (target is BudgetFormTarget.Change && target.budget.limit == limit) {
            form.value = null
            return
        }
        val saving = open.copy(isSaving = true, categoryMissing = false, amountError = null, failure = null)
        runOperation(open, saving) {
            when (target) {
                BudgetFormTarget.Create -> budgets.createBudget(familyId, NewBudget(categoryId, open.month, limit))
                is BudgetFormTarget.Change -> budgets.changeLimit(familyId, target.budget, limit)
            }
        }
    }

    /** «Quitar» pide confirmación (RF-05). */
    fun requestRemoval() = editForm {
        if (it.target is BudgetFormTarget.Change) it.copy(confirmingRemoval = true, failure = null) else it
    }

    fun dismissRemoval() = form.update { if (it?.isRemoving == true) it else it?.copy(confirmingRemoval = false) }

    fun confirmRemoval() {
        val open = form.value ?: return
        val target = open.target as? BudgetFormTarget.Change ?: return
        if (open.isBusy || !open.confirmingRemoval) return
        if (closeIfMonthIsPast(open)) return
        runOperation(open, open.copy(isRemoving = true, confirmingRemoval = false, failure = null)) {
            budgets.deleteBudget(familyId, target.budget)
        }
    }

    /** «Copiar el mes anterior» en un mes editable y vacío (RF-04). Ignorado con otra operación o un diálogo. */
    fun copyPreviousMonth() {
        val content = uiState.value.content as? BudgetsContentState.Content ?: return
        if (!content.canCopyPrevious || form.value != null) return
        val target = month.value
        val current = dates.currentMonth()
        if (!BudgetMonths.isEditable(target, current)) {
            currentMonth.value = current
            notice.value = BudgetsNotice.MonthIsPast
            return
        }
        if (!copying.compareAndSet(expect = false, update = true)) return
        notice.value = null
        viewModelScope.launch {
            try {
                when (val result = budgets.copyPreviousMonth(familyId, target)) {
                    is BudgetResult.Success -> onCopied(result.value)
                    is BudgetResult.Failure -> onCopyFailed(target, result.failure)
                }
            } finally {
                copying.value = false
            }
        }
    }

    fun consumeNotice() {
        notice.value = null
    }

    private fun editableContent(): BudgetsContentState.Content? =
        (uiState.value.content as? BudgetsContentState.Content)
            ?.takeIf { !copying.value && it.canEdit && BudgetMonths.isEditable(month.value, dates.currentMonth()) }

    private fun onCopied(copy: BudgetsCopy) {
        if (copy.omittedArchivedCount > 0) {
            notice.value = BudgetsNotice.CopiedWithOmissions(copy.budgets.size, copy.omittedArchivedCount)
        }
    }

    private fun onCopyFailed(target: YearMonth, failure: BudgetFailure) {
        notice.value = if (failure == BudgetFailure.CurrencyMismatch) {
            BudgetsNotice.CopyCurrencyMismatch
        } else {
            BudgetsNotice.Failed(failure)
        }
        when (failure) {
            // El mes o el anterior ya no son como se veían (también al repetir tras una red incierta).
            BudgetFailure.PeriodNotEmpty, BudgetFailure.NothingToCopy -> {
                refreshAfterCurrent(target)
                viewModelScope.launch { budgets.refresh(familyId, target.minusMonths(1)) }
            }
            BudgetFailure.NotAllowed -> onInsufficientRole()
            else -> Unit
        }
    }

    private fun openForm(target: BudgetFormTarget, categoryId: String?, amountText: String) {
        val currency = currency ?: return
        if (form.value != null) return
        notice.value = null
        form.value = BudgetFormState(target, month.value, currency, categoryId, amountText, amountText)
    }

    // Mientras se guarda o se quita, el diálogo no cambia.
    private fun editForm(transform: (BudgetFormState) -> BudgetFormState) {
        form.update { if (it == null || it.isBusy) it else transform(it) }
    }

    private fun hasChanges(open: BudgetFormState): Boolean = when (open.target) {
        BudgetFormTarget.Create -> open.categoryId != null || open.amountText.isNotEmpty()
        is BudgetFormTarget.Change -> {
            val digits = Money.fractionDigitsOf(open.currency)
            MoneyInput.parse(open.amountText, digits) != MoneyInput.parse(open.initialAmountText, digits)
        }
    }

    private fun closeIfMonthIsPast(open: BudgetFormState): Boolean {
        val current = dates.currentMonth()
        if (BudgetMonths.isEditable(open.month, current)) return false
        currentMonth.value = current
        form.value = null
        notice.value = BudgetsNotice.MonthIsPast
        return true
    }

    private fun runOperation(
        open: BudgetFormState,
        busy: BudgetFormState,
        operation: suspend () -> BudgetResult<*>,
    ) {
        // El indicador se fija antes de lanzar la corrutina: un doble toque no envía dos veces.
        if (!form.compareAndSet(open, busy)) return
        viewModelScope.launch {
            try {
                when (val result = operation()) {
                    is BudgetResult.Success -> form.value = null
                    is BudgetResult.Failure -> onOperationFailed(busy, result.failure)
                }
            } catch (e: CancellationException) {
                form.update { it?.copy(isSaving = false, isRemoving = false) }
                throw e
            }
        }
    }

    private fun onOperationFailed(busy: BudgetFormState, failure: BudgetFailure) {
        val idle = busy.copy(isSaving = false, isRemoving = false, failure = failure)
        when (failure) {
            // La lista ya no es la que se veía: se avisa, se cierra y se vuelve a descargar.
            BudgetFailure.Duplicate, BudgetFailure.NotFound -> {
                form.value = null
                notice.value = BudgetsNotice.Failed(failure)
                refreshAfterCurrent(busy.month)
            }
            BudgetFailure.CategoryNotActive, BudgetFailure.CategoryNotFound -> {
                // Al crear hay que elegir otra; al cambiar, la categoría es la del presupuesto.
                form.value = if (busy.target == BudgetFormTarget.Create) idle.copy(categoryId = null) else idle
                refreshCategories()
            }
            BudgetFailure.CurrencyMismatch -> {
                form.value = idle
                onCurrencyMismatch()
            }
            BudgetFailure.NotAllowed -> {
                form.value = null
                notice.value = BudgetsNotice.Failed(failure)
                onInsufficientRole()
            }
            else -> form.value = idle
        }
    }

    // Un refresco anterior al rechazo puede traer lo de antes: se espera y se pide otro.
    private fun refreshAfterCurrent(target: YearMonth) {
        viewModelScope.launch {
            refreshJobs[target]?.join()
            refreshMonth(target)
        }
    }

    private fun formUiState(
        open: BudgetFormState,
        content: BudgetsContentState,
        list: List<Category>,
    ): BudgetFormUiState {
        val selected = list.filter { it.type == CategoryType.EXPENSE }
            .mapIndexed { position, category -> BudgetCategoryOption(category, position) }
            .firstOrNull { it.category.id == open.categoryId }
        val options = (content as? BudgetsContentState.Content)?.availableCategories.orEmpty()
        return BudgetFormUiState(open, selected, options)
    }

    private fun showMonth(shown: YearMonth) {
        currentMonth.value = dates.currentMonth()
        month.value = shown
        refreshMonths(shown)
    }

    private fun refreshAll() {
        currentMonth.value = dates.currentMonth()
        refreshMonths(month.value)
        refreshCategories()
    }

    private fun refreshCategories() {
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
            availableCategories = availableCategories(list, limits),
        )
    }

    private fun availableCategories(list: List<Category>, limits: List<Budget>): List<BudgetCategoryOption> {
        val budgeted = limits.mapTo(mutableSetOf()) { it.categoryId }
        return list.filter { it.type == CategoryType.EXPENSE }
            .mapIndexed { position, category -> BudgetCategoryOption(category, position) }
            .filter { it.category.status == CategoryStatus.ACTIVE && it.category.id !in budgeted }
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
