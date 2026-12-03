package com.rocioplata.familyfinaiapp.ui.budgets

import com.rocioplata.familyfinaiapp.domain.budgets.BudgetOverview
import java.time.YearMonth

sealed interface BudgetsContentState {
    /** Mes sin datos todavía (ni caché ni respuesta): primera carga. */
    data object Loading : BudgetsContentState

    /**
     * Mes sin datos y el último refresco falló, o los datos no se pueden usar (monedas mezcladas, o mes vacío y
     * moneda de la familia desconocida): error con «Reintentar».
     */
    data object Error : BudgetsContentState

    data class Content(
        val overview: BudgetOverview,
        /** La última descarga completa de los presupuestos o de los movimientos del mes tiene más de 24 h. */
        val isStale: Boolean,
        val isRefreshing: Boolean,
        /** Hay alguna categoría de gasto activa a la que se pueda poner un presupuesto. */
        val hasActiveExpenseCategories: Boolean,
        /** Se puede crear, cambiar, quitar y copiar: mes en curso o siguiente y moneda de la familia conocida. */
        val canEdit: Boolean,
        /** Mes editable, sin presupuestos y con el anterior con alguno (RF-04). */
        val canCopyPrevious: Boolean,
        /** Categorías de gasto activas sin presupuesto en el mes: las que se pueden presupuestar (RF-02). */
        val availableCategories: List<BudgetCategoryOption> = emptyList(),
    ) : BudgetsContentState
}

/** El selector de mes se muestra también al cargar o fallar, para poder cambiar de mes (RF-08). */
data class BudgetsUiState(
    val month: YearMonth,
    val canGoNext: Boolean,
    val isCurrentMonth: Boolean,
    /** Anterior al mes en curso: solo se consulta (RF-11). */
    val isPast: Boolean,
    val content: BudgetsContentState,
    val form: BudgetFormUiState? = null,
    val notice: BudgetsNotice? = null,
    /** Hay una copia del mes anterior en curso: no se admite otra operación. */
    val isCopying: Boolean = false,
)
