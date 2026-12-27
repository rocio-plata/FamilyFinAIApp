package com.rocioplata.familyfinaiapp.ui.transfers

import com.rocioplata.familyfinaiapp.domain.ai.TransferIssue
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import com.rocioplata.familyfinaiapp.domain.movements.DateError
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.NoteError
import com.rocioplata.familyfinaiapp.domain.movements.TitleError
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.ui.movements.FormOptionsState
import com.rocioplata.familyfinaiapp.ui.movements.SuggestionReview
import java.time.LocalDate

/** Avisos de los datos comunes; los de cada familia van en su [TransferSideUiState]. */
data class TransferFormErrors(
    /** Falta elegir la otra familia. */
    val counterpart: Boolean = false,
    val amount: AmountError? = null,
    val title: TitleError? = null,
    val note: NoteError? = null,
    val date: DateError? = null,
)

/** Una de las demás familias de la persona. Las que no se pueden elegir se muestran con su motivo (RF-02). */
data class CounterpartOption(val id: String, val name: String, val currency: String?, val isEligible: Boolean)

/** Lo que se elige en una de las dos familias (RF-03): solo lo activo y del tipo que le corresponde. */
data class TransferSideUiState(
    val familyName: String,
    val categories: List<Category>,
    val categoryId: String?,
    val tags: List<Tag>,
    val tagId: String?,
    val paymentMethods: List<PaymentMethod>,
    val paymentMethodId: String?,
    val options: FormOptionsState,
    val noCategories: Boolean,
    val noPaymentMethods: Boolean,
    val categoryError: Boolean = false,
    val paymentMethodError: Boolean = false,
    /** Lo que el backend rechazó en esta familia, hasta que se cambie o se vuelva a guardar. */
    val failure: MovementFailure? = null,
)

/** Último fallo al guardar. [counterpartName] es la otra familia al fallar: puede dejar de estar elegida. */
data class TransferNotice(val failure: TransferFailure, val counterpartName: String?) {
    override fun toString(): String = "TransferNotice(failure=$failure)"
}

/** Lectura de la transferencia que se edita; en un alta es siempre [Ready], salvo en la de una frecuente, que lee la última. */
sealed interface TransferLoad {
    data object Ready : TransferLoad
    data object Loading : TransferLoad

    /** No se pudo leer, o ya no existe o no se puede editar ([canRetry] falso). */
    data class Failed(val failure: TransferFailure) : TransferLoad {
        val canRetry: Boolean get() = failure is TransferFailure.Movement
    }
}

/** Estado del formulario de una transferencia entre familias (RF-02 a RF-05 de la 021). Vive en el ViewModel. */
data class TransferFormUiState(
    /** Visto desde la familia activa: [TransferDirection.OUT], el dinero sale de ella. */
    val direction: TransferDirection,
    val families: List<CounterpartOption>,
    val counterpartId: String?,
    val amountText: String,
    val amountPreview: Money?,
    /** Moneda de la familia activa; nula si no se conoce: no se puede guardar. */
    val currency: String?,
    val title: String,
    val note: String,
    val date: LocalDate,
    val today: LocalDate,
    val own: TransferSideUiState,
    /** Nulo mientras no se elija la otra familia. */
    val counterpart: TransferSideUiState?,
    val errors: TransferFormErrors,
    val isSaving: Boolean,
    val confirmingDiscard: Boolean,
    val notice: TransferNotice?,
    /** Las familias, el sentido y el tipo no se pueden cambiar (RF-09). */
    val isEditing: Boolean = false,
    val load: TransferLoad = TransferLoad.Ready,
    /** Revisión de una sugerencia de IA (RF-14): título y botón propios, badge, texto original y avisos. */
    val suggestion: SuggestionReview? = null,
    /** Por qué la sugerencia no trae elegida la otra familia, hasta que se elija (RF-16). */
    val issue: TransferIssue? = null,
) {
    val currencyMissing: Boolean get() = currency == null

    /** Ninguna familia se puede elegir: se explica y no se puede guardar. */
    val noEligibleFamilies: Boolean get() = families.none { it.isEligible }
    val canSave: Boolean get() = !isSaving && !currencyMissing && (isEditing || !noEligibleFamilies)

    val origin: TransferSideUiState? get() = if (direction == TransferDirection.OUT) own else counterpart
    val destination: TransferSideUiState? get() = if (direction == TransferDirection.OUT) counterpart else own
}
