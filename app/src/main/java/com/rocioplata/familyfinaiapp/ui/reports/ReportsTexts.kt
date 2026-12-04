package com.rocioplata.familyfinaiapp.ui.reports

import androidx.annotation.StringRes
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.reports.GroupKey
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping

@StringRes
fun ReportGrouping.labelRes(): Int = when (this) {
    ReportGrouping.CATEGORY -> R.string.reports_grouping_category
    ReportGrouping.TAG -> R.string.reports_grouping_tag
    ReportGrouping.PAYMENT_METHOD -> R.string.reports_grouping_payment_method
}

@StringRes
fun MovementType.reportTotalRes(): Int = when (this) {
    MovementType.EXPENSE -> R.string.reports_total_expenses
    MovementType.INCOME -> R.string.reports_total_income
}

@StringRes
fun MovementType.reportEmptyRes(): Int = when (this) {
    MovementType.EXPENSE -> R.string.reports_empty_expenses
    MovementType.INCOME -> R.string.reports_empty_income
}

/** Nombre de los grupos que no tienen uno propio; nulo en los demás. */
@StringRes
fun GroupKey.fallbackNameRes(grouping: ReportGrouping): Int? = when (this) {
    GroupKey.NoTag -> R.string.reports_group_no_tag
    GroupKey.NoPaymentMethod -> R.string.reports_group_no_payment_method
    GroupKey.Unavailable -> when (grouping) {
        ReportGrouping.CATEGORY -> R.string.reports_group_unavailable_category
        ReportGrouping.TAG -> R.string.reports_group_unavailable_tag
        ReportGrouping.PAYMENT_METHOD -> R.string.reports_group_unavailable_payment_method
    }
    is GroupKey.OfCategory, is GroupKey.OfTag, is GroupKey.OfPaymentMethod -> null
}

/** «Archivada» para categorías y etiquetas; «Archivado» para medios de pago. */
@StringRes
fun ReportGrouping.archivedRes(): Int = when (this) {
    ReportGrouping.CATEGORY, ReportGrouping.TAG -> R.string.reports_group_archived_female
    ReportGrouping.PAYMENT_METHOD -> R.string.reports_group_archived_male
}

/** Identificador estable de la fila de un grupo, para la lista y los tests. */
fun GroupKey.tag(): String = when (this) {
    is GroupKey.OfCategory -> "category_$categoryId"
    is GroupKey.OfTag -> "tag_$tagId"
    is GroupKey.OfPaymentMethod -> "method_$paymentMethodId"
    GroupKey.NoTag -> "no_tag"
    GroupKey.NoPaymentMethod -> "no_method"
    GroupKey.Unavailable -> "unavailable"
}
