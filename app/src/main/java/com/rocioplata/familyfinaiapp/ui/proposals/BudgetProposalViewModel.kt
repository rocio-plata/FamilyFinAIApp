package com.rocioplata.familyfinaiapp.ui.proposals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetMonths
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.MoneyInput
import com.rocioplata.familyfinaiapp.domain.movements.FieldValidation
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementValidation
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.YearMonth

/**
 * «Revisar y crear» de una propuesta de presupuestos (RF-10, RF-11 de la 019). Empieza con lo que proponía la tarjeta
 * al abrirse; lo escrito vive aquí y sobrevive a recrear la pantalla (CA-14). Crea las filas marcadas una tras otra,
 * con una sola operación a la vez; un duplicado se omite y otro fallo queda para «Reintentar» (CA-06).
 *
 * [onDone] recibe cuántos se crearon y cuántos se omitieron y cierra la revisión; [onClose] la cierra sin crear nada.
 */
class BudgetProposalViewModel(
    private val budgets: BudgetsRepository,
    private val familyId: String,
    plan: Proposal.BudgetPlan,
    private val currency: String,
    private val dates: MovementDates,
    private val onDone: (created: Int, skipped: Int) -> Unit,
    private val onClose: () -> Unit,
    private val onInsufficientRole: () -> Unit = {},
    private val onCurrencyMismatch: () -> Unit = {},
) : ViewModel() {
    private val month: YearMonth = plan.month
    private val digits = Money.fractionDigitsOf(currency)

    private val form = MutableStateFlow(
        BudgetProposalUiState(
            month = month,
            currency = currency,
            rows = plan.items.map { item ->
                // Un límite en otra moneda no se convierte: el campo queda vacío (como en Presupuestos).
                val text = if (item.limit.currency == currency) MoneyInput.format(item.limit.amountMinor, digits) else ""
                BudgetProposalRow(item.category, amountText = text, initialAmountText = text)
            },
        ),
    )

    /** Categorías que ya tienen presupuesto en el mes, según los datos vigentes. */
    private var budgeted: Set<String> = emptySet()

    // Un solo estado que se cambia en el acto: cada acción ve lo que hizo la anterior.
    val uiState: StateFlow<BudgetProposalUiState> = form.asStateFlow()

    init {
        viewModelScope.launch {
            budgets.budgets(familyId, month).collect { data ->
                budgeted = data.budgets.orEmpty().map { it.categoryId }.toSet()
                form.update { it.withBudgeted() }
            }
        }
        viewModelScope.launch { budgets.refresh(familyId, month) }
    }

    fun onCheckedChange(categoryId: String, checked: Boolean) = editRow(categoryId) { it.copy(checked = checked) }

    /** Un solo monto, como en Presupuestos: sin sumas ni restas. */
    fun onAmountChange(categoryId: String, text: String) = editRow(categoryId) {
        val single = text.filter { c -> c.isDigit() || c == ',' || c == '.' }
        it.copy(amountText = MoneyInput.filter(single, digits), amountError = null)
    }

    fun create() {
        val state = uiState.value
        if (state.isCreating) return
        if (!BudgetMonths.isEditable(month, YearMonth.from(dates.today()))) {
            form.update { it.copy(notice = BudgetProposalNotice.MonthNotEditable) }
            return
        }
        val pending = state.rows.filter { it.isPending }
        if (pending.isEmpty()) return
        val limits = pending.associate { row ->
            row.category.id to MovementValidation.validateAmount(MoneyInput.evaluate(row.amountText, digits))
        }
        if (limits.values.any { it !is FieldValidation.Valid }) {
            form.update { current ->
                current.copy(
                    rows = current.rows.map { row ->
                        val invalid = limits[row.category.id] as? FieldValidation.Invalid
                        if (invalid != null) row.copy(amountError = invalid.error) else row
                    },
                )
            }
            return
        }
        val ids = pending.map { it.category.id }
        // El indicador se fija antes de lanzar la corrutina: un doble toque no envía dos veces.
        val start = form.value
        if (start.isCreating || !form.compareAndSet(start, start.copy(isCreating = true, notice = null))) return
        viewModelScope.launch {
            try {
                createInOrder(ids.associateWith { (limits.getValue(it) as FieldValidation.Valid).value })
            } catch (e: CancellationException) {
                form.update { it.copy(isCreating = false) }
                throw e
            }
        }
    }

    /** Atrás: con cambios sin crear se confirma el descarte; lo ya creado se conserva y se informa. */
    fun requestClose() {
        val state = uiState.value
        if (state.isCreating) return
        if (hasChanges(state)) form.update { it.copy(confirmingDiscard = true) } else finish(state)
    }

    fun confirmDiscard() {
        val state = uiState.value
        if (!state.isCreating) finish(state)
    }

    fun dismissDiscard() = form.update { it.copy(confirmingDiscard = false) }

    fun consumeNotice() = form.update { it.copy(notice = null) }

    private suspend fun createInOrder(limits: Map<String, Long>) {
        for ((categoryId, amountMinor) in limits) {
            val result = budgets.createBudget(familyId, NewBudget(categoryId, month, Money(amountMinor, currency)))
            val outcome = when (result) {
                is BudgetResult.Success -> BudgetRowResult.Created
                is BudgetResult.Failure -> when (result.failure) {
                    BudgetFailure.Duplicate -> BudgetRowResult.Skipped
                    // Lo que afecta a todas las filas detiene el resto: nada más se envía.
                    BudgetFailure.Offline, BudgetFailure.NotAllowed, BudgetFailure.CurrencyMismatch -> {
                        stop(result.failure)
                        return
                    }
                    else -> BudgetRowResult.Failed(result.failure)
                }
            }
            form.update { current ->
                current.copy(rows = current.rows.map { if (it.category.id == categoryId) it.copy(result = outcome) else it })
                    .withBudgeted()
            }
        }
        form.update { it.copy(isCreating = false) }
        val state = uiState.value
        if (state.rows.none { it.result is BudgetRowResult.Failed }) finish(state)
    }

    private fun stop(failure: BudgetFailure) {
        val notice = if (failure == BudgetFailure.Offline) BudgetProposalNotice.Offline else BudgetProposalNotice.Failed(failure)
        form.update { it.copy(isCreating = false, notice = notice) }
        when (failure) {
            BudgetFailure.NotAllowed -> onInsufficientRole()
            BudgetFailure.CurrencyMismatch -> onCurrencyMismatch()
            else -> Unit
        }
    }

    private fun finish(state: BudgetProposalUiState) {
        val created = state.rows.count { it.result == BudgetRowResult.Created }
        val skipped = state.rows.count { it.result == BudgetRowResult.Skipped }
        if (created + skipped > 0) onDone(created, skipped) else onClose()
    }

    private fun hasChanges(state: BudgetProposalUiState): Boolean = state.rows.any { row ->
        row.isEditable && (!row.checked || row.amountText != row.initialAmountText)
    }

    private fun BudgetProposalUiState.withBudgeted() =
        copy(rows = rows.map { it.copy(alreadyBudgeted = !it.isSettled && it.category.id in budgeted) })

    private fun editRow(categoryId: String, transform: (BudgetProposalRow) -> BudgetProposalRow) {
        val state = uiState.value
        if (state.isCreating) return
        if (state.rows.firstOrNull { it.category.id == categoryId }?.isEditable != true) return
        form.update { current ->
            current.copy(rows = current.rows.map { if (it.category.id == categoryId) transform(it) else it })
        }
    }
}
