package com.rocioplata.familyfinaiapp.ui.budgets

import androidx.annotation.StringRes
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetStatus

/** El estado se dice siempre con texto, no solo con color (RF-06). */
@StringRes
fun BudgetStatus.labelRes(): Int = when (this) {
    BudgetStatus.WITHIN -> R.string.budgets_status_within
    BudgetStatus.NEAR -> R.string.budgets_status_near
    BudgetStatus.EXCEEDED -> R.string.budgets_status_exceeded
}
