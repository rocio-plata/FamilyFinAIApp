package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.annotation.StringRes
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetStatus
import com.rocioplata.familyfinaiapp.domain.movements.AmountError

/** El estado se dice siempre con texto, no solo con color (RF-06). */
@StringRes
fun BudgetStatus.labelRes(): Int = when (this) {
    BudgetStatus.WITHIN -> R.string.budgets_status_within
    BudgetStatus.NEAR -> R.string.budgets_status_near
    BudgetStatus.EXCEEDED -> R.string.budgets_status_exceeded
}

/** `Unauthorized` lo resuelve la sesión; los de la copia llegan con la copia. */
@StringRes
fun BudgetFailure.messageRes(): Int = when (this) {
    BudgetFailure.Offline -> R.string.budgets_error_offline
    BudgetFailure.Network -> R.string.budgets_error_network
    BudgetFailure.NotAllowed -> R.string.budgets_error_not_allowed
    BudgetFailure.Duplicate -> R.string.budgets_error_duplicate
    BudgetFailure.NotFound -> R.string.budgets_error_not_found
    BudgetFailure.CategoryNotFound -> R.string.budgets_error_category_not_found
    BudgetFailure.CategoryNotActive -> R.string.budgets_error_category_archived
    BudgetFailure.CategoryNotExpense -> R.string.budgets_error_category_not_expense
    BudgetFailure.CurrencyMismatch -> R.string.budgets_error_currency
    BudgetFailure.InvalidData -> R.string.budgets_error_invalid_data
    BudgetFailure.PeriodNotEmpty,
    BudgetFailure.NothingToCopy,
    BudgetFailure.Unauthorized,
    BudgetFailure.Unknown,
    -> R.string.budgets_error_generic
}

@StringRes
fun BudgetsNotice.messageRes(): Int = when (this) {
    BudgetsNotice.MonthIsPast -> R.string.budgets_notice_month_past
    is BudgetsNotice.Failed -> failure.messageRes()
}

@StringRes
fun AmountError.messageRes(): Int = when (this) {
    AmountError.REQUIRED -> R.string.movement_form_error_amount_required
    AmountError.MUST_BE_POSITIVE -> R.string.movement_form_error_amount_positive
    AmountError.TOO_LARGE -> R.string.movement_form_error_amount_too_large
}
