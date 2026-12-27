package com.rocioplata.familyfinaiapp.ui.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryResult
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.money.AmountEvaluation
import com.rocioplata.familyfinaiapp.domain.money.AmountOperator
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.money.MoneyInput
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import com.rocioplata.familyfinaiapp.domain.movements.DateError
import com.rocioplata.familyfinaiapp.domain.movements.FieldValidation
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementValidation
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodResult
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsRepository
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferPaymentMethod
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideInput
import com.rocioplata.familyfinaiapp.domain.transfers.TransfersRepository
import com.rocioplata.familyfinaiapp.ui.movements.FormOptionsState
import com.rocioplata.familyfinaiapp.ui.movements.MovementDraft
import com.rocioplata.familyfinaiapp.ui.movements.TransferEntry
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * Alta de una transferencia entre la familia activa, [family], y otra de la persona (RF-02 a RF-05 de la 021). Empieza con
 * lo que ya estaba escrito en «Nuevo movimiento» ([entry]). Un solo guardado a la vez: `isSaving` se fija antes de lanzar
 * la corrutina, y el id de la transferencia no cambia entre reintentos (CA-08).
 */
class TransferFormViewModel(
    private val transfers: TransfersRepository,
    private val movements: MovementsRepository,
    private val categories: CategoriesRepository,
    private val paymentMethods: PaymentMethodsRepository,
    private val family: Family,
    otherFamilies: List<Family>,
    private val entry: TransferEntry,
    dates: MovementDates,
    /** Se registró en la familia activa y en la que recibe como parámetro. */
    private val onSaved: (counterpartName: String) -> Unit,
    /** Ya se había registrado con los datos de un intento anterior (DT-02): se avisa y se cierra. */
    private val onAlreadyRegistered: () -> Unit,
    private val onClose: () -> Unit,
    /** Se eligió «Gasto» o «Ingreso»: el borrador vuelve al formulario normal. */
    private val onTypeChange: (MovementDraft, MovementType) -> Unit,
    /** Las familias de la persona, o su moneda, ya no son las que se muestran: que se vuelva a consultar la cabecera. */
    private val onFamiliesOutdated: () -> Unit,
) : ViewModel() {
    private val currency: String? = family.currency?.takeIf { Money.isKnown(it) }
    private val digits: Int = currency?.let { Money.fractionDigitsOf(it) } ?: 0
    private val today: LocalDate = dates.today()

    private val fields = MutableStateFlow(entry.draft.toFields())
    private val families = MutableStateFlow(otherFamilies)
    private val ownOptions = MutableStateFlow(SideOptions(family.id))
    private val counterpartOptions = MutableStateFlow(SideOptions(familyId = null))
    private var counterpartJob: Job? = null

    // Meses de los intentos de guardado: si uno llegó al backend sin que volviera su respuesta, está en uno de ellos.
    private val attemptedMonths = mutableSetOf<YearMonth>()

    val uiState: StateFlow<TransferFormUiState> = combine(
        fields, families, ownOptions, counterpartOptions, ::buildState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), currentState())

    init {
        observe(family.id, ownOptions)
    }

    /**
     * Las familias de la cabecera cambiaron. Si la elegida ya no está, o ya no se puede elegir, queda sin elegir (CA-19);
     * mientras se guarda se conserva y decide el backend.
     */
    fun onOtherFamiliesChange(updated: List<Family>) {
        families.value = updated
        dropMissingCounterpart()
    }

    fun onCounterpartSelect(familyId: String) {
        if (currentState().families.none { it.id == familyId && it.isEligible }) return
        val current = fields.value
        if (current.isSaving || current.counterpartId == familyId) return
        setCounterpart(familyId)
    }

    /** «Invertir» (RF-02): cambia el tipo de cada parte, así que se quitan las categorías y las etiquetas de las dos. */
    fun onInvert() = edit {
        it.copy(
            direction = if (it.direction == TransferDirection.OUT) TransferDirection.IN else TransferDirection.OUT,
            own = it.own.withoutCategory(),
            counterpart = it.counterpart.withoutCategory(),
        )
    }

    /** «Gasto» o «Ingreso»: se vuelve al formulario normal con lo escrito. */
    fun onTypeSelect(type: MovementType) {
        val current = fields.value
        if (!current.isSaving) onTypeChange(current.toDraft(), type)
    }

    fun onAmountChange(text: String) =
        edit { it.copy(amountText = MoneyInput.filter(text, digits), errors = it.errors.copy(amount = null)) }

    fun onAmountOperator(operator: AmountOperator) = onAmountChange(fields.value.amountText + operator.symbol)

    /** Como en el alta normal: una suma o resta se reemplaza por su resultado al salir del campo. */
    fun onAmountFocusLost() = edit(::resolvingAmount)

    fun onTitleChange(text: String) =
        edit { it.copy(title = text.take(MovementValidation.MAX_TITLE_LENGTH), errors = it.errors.copy(title = null)) }

    fun onNoteChange(text: String) =
        edit { it.copy(note = text.take(MovementValidation.MAX_NOTE_LENGTH), errors = it.errors.copy(note = null)) }

    fun onToday() = onDateSelect(today)

    fun onYesterday() = onDateSelect(today.minusDays(1))

    fun onDateSelect(date: LocalDate) = edit {
        if (date.isAfter(today)) it.copy(errors = it.errors.copy(date = DateError.FUTURE))
        else it.copy(date = date, errors = it.errors.copy(date = null))
    }

    fun onCategorySelect(side: TransferSide, categoryId: String) {
        if (shown(side)?.categories?.any { it.id == categoryId } != true) return
        editSide(side) {
            if (it.categoryId == categoryId) it
            else it.copy(categoryId = categoryId, tagId = null, categoryError = false, failure = null)
        }
    }

    /** Tocar la etiqueta elegida la quita. */
    fun onTagSelect(side: TransferSide, tagId: String?) {
        if (tagId != null && shown(side)?.tags?.any { it.id == tagId } != true) return
        editSide(side) { it.copy(tagId = if (tagId == it.tagId) null else tagId, failure = null) }
    }

    fun onPaymentMethodSelect(side: TransferSide, paymentMethodId: String) {
        if (shown(side)?.paymentMethods?.any { it.id == paymentMethodId } != true) return
        editSide(side) { it.copy(paymentMethodId = paymentMethodId, paymentMethodError = false, failure = null) }
    }

    /** Vuelve a pedir las categorías y los medios de una de las familias. */
    fun retryOptions(side: TransferSide) = refresh(optionsOf(side))

    /** Valida las dos partes y guarda. Con algo inválido no llama al backend y avisa junto a cada campo (CA-04). */
    fun save() {
        if (fields.value.isSaving || fields.value.confirmingDiscard) return
        edit(::resolvingAmount)
        val current = fields.value
        val state = currentState()
        val request = validate(current, state) ?: return
        val counterpartName = state.counterpart?.familyName.orEmpty()
        val saving = current.copy(isSaving = true, notice = null, errors = TransferFormErrors())
            .copy(own = current.own.withoutErrors(), counterpart = current.counterpart.withoutErrors())
        if (!fields.compareAndSet(current, saving)) return
        attemptedMonths += YearMonth.from(request.date)
        viewModelScope.launch {
            try {
                onResult(transfers.createTransfer(family.id, request), request.counterpartFamilyId, counterpartName)
            } catch (e: CancellationException) {
                fields.update { it.copy(isSaving = false) }
                throw e
            }
        }
    }

    /** Atrás y la «X». Con algo escrito o elegido pide confirmar el descarte. */
    fun requestClose() {
        val current = fields.value
        if (current.isSaving || current.confirmingDiscard) return
        if (current.toBlankComparable() != Fields(date = today)) {
            fields.update { it.copy(confirmingDiscard = true) }
        } else {
            onClose()
        }
    }

    fun confirmDiscard() {
        if (fields.value.confirmingDiscard && !fields.value.isSaving) onClose()
    }

    fun dismissDiscard() = fields.update { it.copy(confirmingDiscard = false) }

    fun consumeNotice() = fields.update { it.copy(notice = null) }

    private fun onResult(result: TransferResult<*>, counterpartId: String, counterpartName: String) {
        when (result) {
            is TransferResult.Success -> {
                fields.update { it.copy(isSaving = false) }
                onSaved(counterpartName)
            }
            is TransferResult.Failure ->
                if (result.failure == TransferFailure.AlreadyExists) {
                    refreshAttempted(counterpartId)
                    fields.update { it.copy(isSaving = false) }
                    onAlreadyRegistered()
                } else {
                    onSaveFailed(result.failure, counterpartName)
                }
        }
    }

    // La transferencia registrada tiene los datos de un intento anterior, no los que hay en el formulario.
    private fun refreshAttempted(counterpartId: String) {
        for (month in attemptedMonths) {
            for (id in listOf(family.id, counterpartId)) viewModelScope.launch { movements.refresh(id, month) }
        }
    }

    // Ningún fallo borra lo escrito: se quita solo lo que ya no está disponible y se actualizan las opciones.
    private fun onSaveFailed(failure: TransferFailure, counterpartName: String) {
        fields.update { it.copy(isSaving = false, notice = TransferNotice(failure, counterpartName)) }
        when (failure) {
            is TransferFailure.Side -> onSideFailed(failure.side, failure.failure)
            TransferFailure.CounterpartNotAccessible -> {
                setCounterpart(null)
                onFamiliesOutdated()
            }
            TransferFailure.NotManageable -> onFamiliesOutdated()
            is TransferFailure.Movement -> when (failure.failure) {
                MovementFailure.FutureDate -> edit { it.copy(errors = it.errors.copy(date = DateError.FUTURE)) }
                MovementFailure.NotAllowed, MovementFailure.CurrencyMismatch -> onFamiliesOutdated()
                else -> Unit
            }
            TransferFailure.AlreadyExists, TransferFailure.NotFound -> Unit
        }
        // Las familias pudieron cambiar mientras se guardaba.
        dropMissingCounterpart()
    }

    private fun onSideFailed(side: TransferSide, failure: MovementFailure) {
        editSide(side) {
            when (failure) {
                MovementFailure.CategoryUnavailable, MovementFailure.TypeMismatch -> it.withoutCategory()
                MovementFailure.TagUnavailable -> it.copy(tagId = null)
                MovementFailure.PaymentMethodUnavailable -> it.copy(paymentMethodId = null)
                else -> it
            }.copy(failure = failure)
        }
        when (failure) {
            MovementFailure.CategoryUnavailable, MovementFailure.TypeMismatch, MovementFailure.TagUnavailable,
            MovementFailure.PaymentMethodUnavailable,
            -> refresh(optionsOf(side))
            MovementFailure.CurrencyMismatch -> onFamiliesOutdated()
            else -> Unit
        }
    }

    private fun dropMissingCounterpart() {
        val current = fields.value
        val id = current.counterpartId ?: return
        if (current.isSaving || families.value.any { it.id == id && it.isEligible() }) return
        setCounterpart(null)
    }

    /** Lo elegido para la familia anterior se quita y su carga, si seguía en curso, se cancela. */
    private fun setCounterpart(familyId: String?) {
        counterpartJob?.cancel()
        counterpartOptions.value = SideOptions(familyId)
        fields.update {
            it.copy(counterpartId = familyId, counterpart = SideFields(), errors = it.errors.copy(counterpart = false))
        }
        counterpartJob = familyId?.let { observe(it, counterpartOptions) }
    }

    private fun observe(familyId: String, options: MutableStateFlow<SideOptions>): Job = viewModelScope.launch {
        launch { categories.categories(familyId).collect { data -> options.of(familyId) { it.copy(categories = data.categories) } } }
        launch {
            paymentMethods.paymentMethods(familyId).collect { data ->
                options.of(familyId) { it.copy(paymentMethods = data.paymentMethods) }
            }
        }
        launch {
            val lastUsed = movements.lastUsedPaymentMethodId(familyId)
            options.of(familyId) { it.copy(lastUsedPaymentMethodId = lastUsed) }
        }
        refreshOptions(familyId, options)
    }

    private fun refresh(options: MutableStateFlow<SideOptions>) {
        val familyId = options.value.familyId ?: return
        viewModelScope.launch { refreshOptions(familyId, options) }
    }

    private suspend fun refreshOptions(familyId: String, options: MutableStateFlow<SideOptions>) {
        options.of(familyId) { it.copy(refreshFailed = false) }
        coroutineScope {
            launch {
                if (categories.refresh(familyId) is CategoryResult.Failure) options.of(familyId) { it.copy(refreshFailed = true) }
            }
            launch {
                if (paymentMethods.refresh(familyId) is PaymentMethodResult.Failure) {
                    options.of(familyId) { it.copy(refreshFailed = true) }
                }
            }
        }
    }

    // Una respuesta que llega cuando ya se eligió otra familia no toca sus opciones.
    private fun MutableStateFlow<SideOptions>.of(familyId: String, transform: (SideOptions) -> SideOptions) =
        update { if (it.familyId == familyId) transform(it) else it }

    private fun optionsOf(side: TransferSide) = if (side == TransferSide.OWN) ownOptions else counterpartOptions

    private fun shown(side: TransferSide): TransferSideUiState? =
        currentState().let { if (side == TransferSide.OWN) it.own else it.counterpart }

    // Mientras se guarda, el formulario no cambia.
    private fun edit(transform: (Fields) -> Fields) = fields.update { if (it.isSaving) it else transform(it) }

    private fun editSide(side: TransferSide, transform: (SideFields) -> SideFields) = edit {
        if (side == TransferSide.OWN) it.copy(own = transform(it.own)) else it.copy(counterpart = transform(it.counterpart))
    }

    private fun resolvingAmount(current: Fields): Fields {
        if (!MoneyInput.isExpression(current.amountText)) return current
        val resolved = MoneyInput.resolve(current.amountText, digits)
            ?: return current.copy(errors = current.errors.copy(amount = validateAmount(current.amountText).errorOrNull()))
        return current.copy(amountText = resolved, errors = current.errors.copy(amount = null))
    }

    private fun validateAmount(text: String): FieldValidation<Long, AmountError> =
        MovementValidation.validateAmount(MoneyInput.evaluate(text, digits))

    private fun <E> FieldValidation<*, E>.errorOrNull(): E? = (this as? FieldValidation.Invalid)?.error

    private fun validate(current: Fields, state: TransferFormUiState): NewTransfer? {
        // Sin moneda o sin familias elegibles la pantalla lo explica y deshabilita «Guardar».
        if (currency == null || state.noEligibleFamilies) return null
        val amount = validateAmount(current.amountText)
        val title = MovementValidation.validateTitle(current.title)
        val note = MovementValidation.validateNote(current.note)
        val date = MovementValidation.validateDate(current.date, today)
        val counterpartId = state.counterpartId
        val own = state.own.toInput()
        val counterpart = state.counterpart?.toInput()
        if (amount is FieldValidation.Valid && title is FieldValidation.Valid && note is FieldValidation.Valid &&
            date is FieldValidation.Valid && counterpartId != null && own != null && counterpart != null
        ) {
            return NewTransfer(
                id = entry.transferId,
                direction = current.direction,
                counterpartFamilyId = counterpartId,
                amount = Money(amount.value, currency),
                title = title.value,
                note = note.value,
                date = date.value,
                own = own,
                counterpart = counterpart,
            )
        }
        fields.update {
            it.copy(
                errors = TransferFormErrors(
                    counterpart = counterpartId == null,
                    amount = amount.errorOrNull(),
                    title = title.errorOrNull(),
                    note = note.errorOrNull(),
                    date = date.errorOrNull(),
                ),
                own = it.own.missingIn(state.own),
                counterpart = state.counterpart?.let { shown -> it.counterpart.missingIn(shown) } ?: it.counterpart,
            )
        }
        return null
    }

    private fun TransferSideUiState.toInput(): TransferSideInput? {
        return TransferSideInput(categoryId ?: return null, tagId, paymentMethodId ?: return null)
    }

    private fun SideFields.missingIn(shown: TransferSideUiState) =
        copy(categoryError = shown.categoryId == null, paymentMethodError = shown.paymentMethodId == null, failure = null)

    private fun currentState() = buildState(fields.value, families.value, ownOptions.value, counterpartOptions.value)

    private fun Family.isEligible() = this@TransferFormViewModel.currency != null &&
        currency == this@TransferFormViewModel.currency

    private fun buildState(
        fields: Fields,
        families: List<Family>,
        ownOptions: SideOptions,
        counterpartOptions: SideOptions,
    ): TransferFormUiState {
        val counterpart = families.firstOrNull { it.id == fields.counterpartId }
        val ownIsOrigin = fields.direction == TransferDirection.OUT
        return TransferFormUiState(
            direction = fields.direction,
            families = families.map { CounterpartOption(it.id, it.name, it.currency, it.isEligible()) },
            counterpartId = counterpart?.id,
            amountText = fields.amountText,
            amountPreview = amountPreview(fields.amountText),
            currency = currency,
            title = fields.title,
            note = fields.note,
            date = fields.date,
            today = today,
            own = sideState(family.name, isOrigin = ownIsOrigin, fields.own, ownOptions),
            counterpart = counterpart?.let { sideState(it.name, isOrigin = !ownIsOrigin, fields.counterpart, counterpartOptions) },
            errors = fields.errors,
            isSaving = fields.isSaving,
            confirmingDiscard = fields.confirmingDiscard,
            notice = fields.notice,
        )
    }

    private fun sideState(name: String, isOrigin: Boolean, fields: SideFields, options: SideOptions): TransferSideUiState {
        val type = if (isOrigin) CategoryType.EXPENSE else CategoryType.INCOME
        val offered = options.categories.orEmpty().filter { it.type == type && it.status == CategoryStatus.ACTIVE }
        val category = offered.firstOrNull { it.id == fields.categoryId }
        val tags = category?.tags.orEmpty().filter { it.status == TagStatus.ACTIVE }.sortedBy { it.displayOrder }
        val methods = options.paymentMethods.orEmpty().filter { it.status == PaymentMethodStatus.ACTIVE }
        return TransferSideUiState(
            familyName = name,
            categories = offered,
            categoryId = category?.id,
            tags = tags,
            tagId = fields.tagId?.takeIf { id -> tags.any { it.id == id } },
            paymentMethods = methods,
            paymentMethodId = fields.paymentMethodId?.takeIf { id -> methods.any { it.id == id } }
                ?: TransferPaymentMethod.propose(methods, options.lastUsedPaymentMethodId),
            options = when {
                options.categories != null && options.paymentMethods != null -> FormOptionsState.Ready
                options.refreshFailed -> FormOptionsState.Error
                else -> FormOptionsState.Loading
            },
            noCategories = options.categories != null && offered.isEmpty(),
            noPaymentMethods = options.paymentMethods != null && methods.isEmpty(),
            categoryError = fields.categoryError,
            paymentMethodError = fields.paymentMethodError,
            failure = fields.failure,
        )
    }

    private fun amountPreview(text: String): Money? {
        if (currency == null || !MoneyInput.isExpression(text)) return null
        return (MoneyInput.evaluate(text, digits) as? AmountEvaluation.Value)?.let { Money(it.amountMinor, currency) }
    }

    private fun MovementDraft.toFields() = Fields(
        direction = if (type == MovementType.EXPENSE) TransferDirection.OUT else TransferDirection.IN,
        amountText = amountText,
        title = title,
        note = note,
        date = date,
        own = SideFields(categoryId, tagId, paymentMethodId),
    )

    private fun Fields.toDraft() = MovementDraft(
        type = if (direction == TransferDirection.OUT) MovementType.EXPENSE else MovementType.INCOME,
        amountText = amountText,
        title = title,
        note = note,
        date = date,
        categoryId = own.categoryId,
        tagId = own.tagId,
        paymentMethodId = own.paymentMethodId,
    )

    /** Solo lo que la persona escribió o eligió, para compararlo con un formulario vacío. */
    private fun Fields.toBlankComparable() = Fields(
        direction = direction,
        counterpartId = counterpartId,
        amountText = amountText,
        title = title.trim(),
        note = note.trim(),
        date = date,
        own = own.withoutErrors(),
        counterpart = counterpart.withoutErrors(),
    )

    /** Opciones de una familia tal como llegan de los repositorios; nulas mientras no hay datos. */
    private data class SideOptions(
        val familyId: String?,
        val categories: List<Category>? = null,
        val paymentMethods: List<PaymentMethod>? = null,
        val lastUsedPaymentMethodId: String? = null,
        val refreshFailed: Boolean = false,
    )

    /** Lo elegido por la persona; sin medio elegido, el estado propone uno (P-10). */
    private data class SideFields(
        val categoryId: String? = null,
        val tagId: String? = null,
        val paymentMethodId: String? = null,
        val categoryError: Boolean = false,
        val paymentMethodError: Boolean = false,
        val failure: MovementFailure? = null,
    ) {
        fun withoutCategory() = copy(categoryId = null, tagId = null, categoryError = false, failure = null)
        fun withoutErrors() = copy(categoryError = false, paymentMethodError = false, failure = null)
    }

    private data class Fields(
        val direction: TransferDirection = TransferDirection.OUT,
        val counterpartId: String? = null,
        val amountText: String = "",
        val title: String = "",
        val note: String = "",
        val date: LocalDate,
        val own: SideFields = SideFields(),
        val counterpart: SideFields = SideFields(),
        val errors: TransferFormErrors = TransferFormErrors(),
        val isSaving: Boolean = false,
        val confirmingDiscard: Boolean = false,
        val notice: TransferNotice? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
