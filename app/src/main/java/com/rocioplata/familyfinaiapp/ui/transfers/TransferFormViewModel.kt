package com.rocioplata.familyfinaiapp.ui.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.domain.ai.TransferIssue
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
import com.rocioplata.familyfinaiapp.domain.movements.CategoryChange
import com.rocioplata.familyfinaiapp.domain.movements.DateError
import com.rocioplata.familyfinaiapp.domain.movements.FieldValidation
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementValidation
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.movements.NoteUpdate
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodResult
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsRepository
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferChanges
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferPaymentMethod
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideChange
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * Alta de una transferencia entre la familia activa, [family], y otra de la persona (RF-02 a RF-05 de la 021). Empieza con
 * lo que ya estaba escrito en «Nuevo movimiento» ([entry]). Un solo guardado a la vez: `isSaving` se fija antes de lanzar
 * la corrutina, y el id de la transferencia no cambia entre reintentos (CA-08).
 *
 * Con [editedMovementId] edita la transferencia de [entry] (RF-09): lee sus dos partes del backend, no deja cambiar las
 * familias ni el sentido, conserva lo archivado que ya tenía y envía solo lo modificado.
 *
 * Con [TransferEntry.prefill] revisa una sugerencia de IA (RF-14 a RF-16), que [submit] confirma: la categoría y la etiqueta
 * de la otra familia se rellenan con las de la última transferencia igual, sin pisar lo elegido.
 *
 * Con [TransferEntry.frequent] registra una que suele repetirse (RF-20): lee las dos partes de la última y empieza con sus
 * datos y la fecha de hoy; lo que ya no esté activo queda vacío.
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
    /** Al editar, el movimiento de [family] desde el que se abrió; nulo en un alta. */
    private val editedMovementId: String? = null,
    /** La edición cambió el mes: el detalle desde el que se abrió ya no encontraría el movimiento. */
    private val onMovedToAnotherMonth: () -> Unit = onClose,
    /** Cómo se guarda el alta; nulo para la normal ([TransfersRepository.createTransfer]). Se ignora al editar. */
    private val submit: (suspend (NewTransfer) -> TransferSubmitResult)? = null,
    /** [submit] dijo que la sugerencia ya no existe. */
    private val onGone: () -> Unit = onClose,
) : ViewModel() {
    private val isEditing = editedMovementId != null
    private val familyCurrency: String? = family.currency?.takeIf { Money.isKnown(it) }
    private val today: LocalDate = dates.today()

    private val fields = MutableStateFlow(entry.draft.toFields().copy(awaitingLast = entry.frequent != null))
    private val families = MutableStateFlow(otherFamilies)
    private val ownOptions = MutableStateFlow(SideOptions(family.id))
    private val counterpartOptions = MutableStateFlow(SideOptions(familyId = null))
    private var counterpartJob: Job? = null
    private var latestJob: Job? = null

    // La familia que propone la sugerencia, si se puede elegir; forma parte de lo que el descarte da por «sin cambios».
    private val proposedCounterpartId: String? =
        entry.prefill?.counterpartFamilyId?.takeIf { id -> otherFamilies.any { it.id == id && it.isEligible() } }

    // Con lo que empezó el alta de una frecuente: lo que el descarte da por «sin cambios».
    private var frequentStart: Fields? = null

    // Meses de los intentos de guardado: si uno llegó al backend sin que volviera su respuesta, está en uno de ellos.
    private val attemptedMonths = mutableSetOf<YearMonth>()

    val uiState: StateFlow<TransferFormUiState> = combine(
        fields, families, ownOptions, counterpartOptions, ::buildState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), currentState())

    init {
        observe(family.id, ownOptions)
        if (isEditing) loadTransfer()
        entry.frequent?.let(::loadLast)
        entry.prefill?.let { prefill ->
            if (proposedCounterpartId != null) setCounterpart(proposedCounterpartId) else fields.update { it.copy(issue = issueOf(prefill)) }
        }
    }

    // La cabecera puede saber algo que el backend aún no sabía al sugerir, o al revés.
    private fun issueOf(prefill: TransferPrefill): TransferIssue? {
        val id = prefill.counterpartFamilyId ?: return prefill.issue
        return if (families.value.any { it.id == id }) TransferIssue.OTHER_CURRENCY else TransferIssue.AMBIGUOUS_FAMILY
    }

    /** Vuelve a pedir la transferencia que se edita, o la última de una frecuente, si no se pudo leer. */
    fun retryLoad() {
        val current = fields.value
        if (current.loadFailure == null) return
        if (isEditing && current.original == null) loadTransfer()
        if (current.awaitingLast) entry.frequent?.let(::loadLast)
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
        if (isEditing || currentState().families.none { it.id == familyId && it.isEligible }) return
        val current = fields.value
        if (current.isSaving || current.counterpartId == familyId) return
        setCounterpart(familyId)
    }

    /** «Invertir» (RF-02): cambia el tipo de cada parte, así que se quitan las categorías y las etiquetas de las dos. */
    fun onInvert() {
        edit {
            if (isEditing) return@edit it
            it.copy(
                direction = if (it.direction == TransferDirection.OUT) TransferDirection.IN else TransferDirection.OUT,
                own = it.own.withoutCategory(),
                counterpart = it.counterpart.withoutCategory(),
            )
        }
        fillFromLatest()
    }

    /** «Gasto» o «Ingreso»: se vuelve al formulario normal con lo escrito. */
    fun onTypeSelect(type: MovementType) {
        val current = fields.value
        if (!current.isSaving && !isEditing) onTypeChange(current.toDraft(), type)
    }

    fun onAmountChange(text: String) =
        edit { it.copy(amountText = MoneyInput.filter(text, it.digits()), errors = it.errors.copy(amount = null)) }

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
        if (fields.value.isSaving || fields.value.confirmingDiscard || !fields.value.isLoaded()) return
        edit(::resolvingAmount)
        val current = fields.value
        val state = currentState()
        val valid = validate(current, state) ?: return
        val counterpartName = state.counterpart?.familyName.orEmpty()
        val original = current.original
        if (original != null) {
            saveChanges(current, original, changesOf(valid, original), counterpartName)
            return
        }
        val request = valid.toNewTransfer(current.direction)
        if (!startSaving(current)) return
        attemptedMonths += YearMonth.from(request.date)
        launchSave {
            val result = submit?.invoke(request) ?: transfers.createTransfer(family.id, request).asSubmitResult()
            onResult(result, request.counterpartFamilyId, counterpartName)
        }
    }

    private fun TransferResult<*>.asSubmitResult() = when (this) {
        is TransferResult.Success -> TransferSubmitResult.Success
        is TransferResult.Failure -> TransferSubmitResult.Failure(failure)
    }

    private fun saveChanges(current: Fields, original: Transfer, changes: TransferChanges, counterpartName: String) {
        if (changes.isEmpty) {
            onClose()
            return
        }
        if (!startSaving(current)) return
        launchSave {
            when (val result = transfers.editTransfer(family.id, original.id, changes)) {
                is TransferResult.Failure -> onEditFailed(result.failure, counterpartName)
                is TransferResult.Success -> {
                    fields.update { it.copy(isSaving = false) }
                    val month = YearMonth.from(original.own.date)
                    if (changes.date != null && YearMonth.from(changes.date) != month) onMovedToAnotherMonth() else onClose()
                }
            }
        }
    }

    private fun startSaving(current: Fields): Boolean {
        val saving = current.copy(isSaving = true, notice = null, errors = TransferFormErrors())
            .copy(own = current.own.withoutErrors(), counterpart = current.counterpart.withoutErrors())
        return fields.compareAndSet(current, saving)
    }

    private fun launchSave(block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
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
        val prefill = entry.prefill
        val untouched = when {
            isEditing -> current.original?.toFields()?.toBlankComparable()
            prefill != null -> prefill.start.toFields().copy(counterpartId = proposedCounterpartId).toBlankComparable()
            entry.frequent != null -> frequentStart?.toBlankComparable()
            else -> Fields(date = today)
        }
        // Sin la transferencia leída, o si ya no se puede editar, no hay nada que descartar.
        if (current.isLoaded() && current.toBlankComparable() != untouched) {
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

    private fun onResult(result: TransferSubmitResult, counterpartId: String, counterpartName: String) {
        when (result) {
            TransferSubmitResult.Success -> {
                fields.update { it.copy(isSaving = false) }
                onSaved(counterpartName)
            }
            TransferSubmitResult.Gone -> {
                fields.update { it.copy(isSaving = false) }
                onGone()
            }
            is TransferSubmitResult.Failure ->
                if (result.failure == TransferFailure.AlreadyExists) {
                    refreshAttempted(counterpartId)
                    fields.update { it.copy(isSaving = false) }
                    onAlreadyRegistered()
                } else {
                    onSaveFailed(result.failure, counterpartName)
                }
        }
    }

    private fun loadTransfer() {
        fields.update { it.copy(loadFailure = null) }
        viewModelScope.launch {
            when (val result = transfers.transfer(family.id, entry.transferId)) {
                is TransferResult.Failure -> onUnavailable(result.failure)
                is TransferResult.Success -> {
                    val counterpartId = result.value.own.transfer?.counterpartFamilyId
                    if (counterpartId == null) {
                        onUnavailable(TransferFailure.NotManageable)
                    } else {
                        fields.value = result.value.toFields()
                        counterpartOptions.value = SideOptions(counterpartId)
                        counterpartJob = observe(counterpartId, counterpartOptions)
                    }
                }
            }
        }
    }

    private fun loadLast(frequent: Proposal.MissingTransfer) {
        fields.update { it.copy(loadFailure = null) }
        viewModelScope.launch {
            when (val result = transfers.transfer(family.id, frequent.lastTransferId)) {
                is TransferResult.Failure -> onUnavailable(result.failure)
                is TransferResult.Success -> startFrom(result.value)
            }
        }
    }

    // Si la otra familia ya no se puede elegir, queda sin elegir y el formulario dice por qué.
    private fun startFrom(last: Transfer) {
        val known = last.toFields()
        val counterpartId = known.counterpartId?.takeIf { id -> families.value.any { it.id == id && it.isEligible() } }
        setCounterpart(counterpartId)
        val start = known.copy(
            counterpartId = counterpartId,
            amountText = known.amountText.takeIf { last.own.amount.currency == familyCurrency }.orEmpty(),
            date = today,
            own = known.own.copy(proposesPaymentMethod = false),
            counterpart = if (counterpartId == null) SideFields() else known.counterpart.copy(proposesPaymentMethod = false),
            original = null,
        )
        frequentStart = start
        fields.value = start
    }

    private fun onEditFailed(failure: TransferFailure, counterpartName: String) = when (failure) {
        TransferFailure.NotFound, TransferFailure.NotManageable, TransferFailure.CounterpartNotAccessible -> onUnavailable(failure)
        else -> onSaveFailed(failure, counterpartName)
    }

    /** No hay transferencia que editar. Si ya no existe o no es de la persona, se refresca el mes para que el detalle lo diga. */
    private fun onUnavailable(failure: TransferFailure) {
        val shown = if (failure == TransferFailure.CounterpartNotAccessible) TransferFailure.NotManageable else failure
        val original = fields.value.original
        fields.update { it.copy(isSaving = false, loadFailure = shown) }
        if (shown == TransferFailure.NotManageable) onFamiliesOutdated()
        if (shown != TransferFailure.NotManageable && shown != TransferFailure.NotFound) return
        viewModelScope.launch {
            val date = original?.own?.date
                ?: entry.frequent?.lastDate
                ?: movements.movement(family.id, checkNotNull(editedMovementId)).first()?.date
                ?: return@launch
            movements.refresh(family.id, YearMonth.from(date))
        }
        original?.own?.transfer?.counterpartFamilyId?.let { id ->
            if (shown == TransferFailure.NotFound) {
                viewModelScope.launch { movements.refresh(id, YearMonth.from(original.own.date)) }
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
        // Al editar, la otra familia es fija: si se perdió el acceso, lo dice el backend al guardar.
        if (isEditing) return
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
            it.copy(
                counterpartId = familyId,
                counterpart = SideFields(),
                errors = it.errors.copy(counterpart = false),
                issue = it.issue.takeIf { familyId == null },
            )
        }
        counterpartJob = familyId?.let { observe(it, counterpartOptions) }
        fillFromLatest()
    }

    /**
     * Al revisar una sugerencia, propone la categoría y la etiqueta de la última transferencia igual (RF-15). Solo si aún no
     * se eligió categoría; lo que ya no esté activo no se ofrece y queda vacío. Si no se pudo leer, se elige a mano.
     */
    private fun fillFromLatest() {
        latestJob?.cancel()
        if (entry.prefill == null) return
        val asked = fields.value
        val counterpartId = asked.counterpartId ?: return
        latestJob = viewModelScope.launch {
            val result = transfers.latestTransfer(family.id, counterpartId, asked.direction)
            val latest = (result as? TransferResult.Success)?.value?.counterpart ?: return@launch
            edit {
                if (it.counterpartId != counterpartId || it.direction != asked.direction || it.counterpart.categoryId != null) {
                    return@edit it
                }
                val filled = it.counterpart.copy(categoryId = latest.categoryId, tagId = latest.tagId, categoryError = false)
                it.copy(counterpart = filled, filledCategory = CategoryChange(latest.categoryId, latest.tagId))
            }
        }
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
    private fun edit(transform: (Fields) -> Fields) =
        fields.update { if (it.isSaving || !it.isLoaded()) it else transform(it) }

    private fun editSide(side: TransferSide, transform: (SideFields) -> SideFields) = edit {
        if (side == TransferSide.OWN) it.copy(own = transform(it.own)) else it.copy(counterpart = transform(it.counterpart))
    }

    private fun resolvingAmount(current: Fields): Fields {
        if (!MoneyInput.isExpression(current.amountText)) return current
        val digits = current.digits()
        val resolved = MoneyInput.resolve(current.amountText, digits)
            ?: return current.copy(errors = current.errors.copy(amount = validateAmount(current.amountText, digits).errorOrNull()))
        return current.copy(amountText = resolved, errors = current.errors.copy(amount = null))
    }

    private fun validateAmount(text: String, digits: Int): FieldValidation<Long, AmountError> =
        MovementValidation.validateAmount(MoneyInput.evaluate(text, digits))

    private fun <E> FieldValidation<*, E>.errorOrNull(): E? = (this as? FieldValidation.Invalid)?.error

    private fun validate(current: Fields, state: TransferFormUiState): Valid? {
        // Sin moneda o sin familias elegibles la pantalla lo explica y deshabilita «Guardar».
        val currency = current.currency()
        if (currency == null || (!isEditing && state.noEligibleFamilies)) return null
        val amount = validateAmount(current.amountText, current.digits())
        val title = MovementValidation.validateTitle(current.title)
        val note = MovementValidation.validateNote(current.note)
        val date = MovementValidation.validateDate(current.date, today)
        val counterpartId = state.counterpartId
        // Al editar vale lo que ya tenía cada parte, aunque sus opciones aún no se hayan podido leer.
        val own = if (isEditing) current.own.toInput() else state.own.toInput()
        val counterpart = if (isEditing) current.counterpart.toInput() else state.counterpart?.toInput()
        if (amount is FieldValidation.Valid && title is FieldValidation.Valid && note is FieldValidation.Valid &&
            date is FieldValidation.Valid && counterpartId != null && own != null && counterpart != null
        ) {
            return Valid(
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
                own = if (isEditing) it.own.markingMissing() else it.own.missingIn(state.own),
                counterpart = when {
                    isEditing -> it.counterpart.markingMissing()
                    else -> state.counterpart?.let { shown -> it.counterpart.missingIn(shown) } ?: it.counterpart
                },
            )
        }
        return null
    }

    private fun Valid.toNewTransfer(direction: TransferDirection) = NewTransfer(
        id = entry.transferId,
        direction = direction,
        counterpartFamilyId = counterpartFamilyId,
        amount = amount,
        title = title,
        note = note,
        date = date,
        own = own,
        counterpart = counterpart,
    )

    private fun changesOf(valid: Valid, original: Transfer): TransferChanges {
        val common = original.own
        return TransferChanges(
            amount = valid.amount.takeIf { it != common.amount },
            title = valid.title.takeIf { it != common.title },
            note = when {
                valid.note == common.note -> NoteUpdate.Unchanged
                valid.note == null -> NoteUpdate.Remove
                else -> NoteUpdate.Set(valid.note)
            },
            date = valid.date.takeIf { it != common.date },
            own = valid.own.changeFrom(original.own),
            counterpart = valid.counterpart.changeFrom(original.counterpart),
        )
    }

    private fun TransferSideInput.changeFrom(original: Movement) = TransferSideChange(
        category = CategoryChange(categoryId, tagId).takeIf { categoryId != original.categoryId || tagId != original.tagId },
        paymentMethodId = paymentMethodId.takeIf { it != original.paymentMethodId },
    )

    private fun SideFields.toInput(): TransferSideInput? {
        return TransferSideInput(categoryId ?: return null, tagId, paymentMethodId ?: return null)
    }

    private fun TransferSideUiState.toInput(): TransferSideInput? {
        return TransferSideInput(categoryId ?: return null, tagId, paymentMethodId ?: return null)
    }

    private fun SideFields.markingMissing() =
        copy(categoryError = categoryId == null, paymentMethodError = paymentMethodId == null, failure = null)

    private fun SideFields.missingIn(shown: TransferSideUiState) =
        copy(categoryError = shown.categoryId == null, paymentMethodError = shown.paymentMethodId == null, failure = null)

    private fun currentState() = buildState(fields.value, families.value, ownOptions.value, counterpartOptions.value)

    private fun Family.isEligible() = familyCurrency != null && currency == familyCurrency

    private fun buildState(
        fields: Fields,
        families: List<Family>,
        ownOptions: SideOptions,
        counterpartOptions: SideOptions,
    ): TransferFormUiState {
        val counterpart = families.firstOrNull { it.id == fields.counterpartId }
        val original = fields.original
        // Al editar, el nombre lo da la propia transferencia si la familia ya no está en la cabecera.
        val counterpartName = counterpart?.name ?: original?.own?.transfer?.counterpartFamilyName
        val ownIsOrigin = fields.direction == TransferDirection.OUT
        return TransferFormUiState(
            direction = fields.direction,
            families = families.map { CounterpartOption(it.id, it.name, it.currency, it.isEligible()) },
            counterpartId = if (isEditing) fields.counterpartId else counterpart?.id,
            amountText = fields.amountText,
            amountPreview = amountPreview(fields),
            currency = fields.currency(),
            title = fields.title,
            note = fields.note,
            date = fields.date,
            today = today,
            own = sideState(family.name, isOrigin = ownIsOrigin, fields.own, ownOptions, original?.own),
            counterpart = counterpartName?.let {
                sideState(it, isOrigin = !ownIsOrigin, fields.counterpart, counterpartOptions, original?.counterpart)
            },
            errors = fields.errors,
            isSaving = fields.isSaving,
            confirmingDiscard = fields.confirmingDiscard,
            notice = fields.notice,
            isEditing = isEditing,
            load = when {
                fields.loadFailure != null -> TransferLoad.Failed(fields.loadFailure)
                fields.isLoaded() -> TransferLoad.Ready
                else -> TransferLoad.Loading
            },
            suggestion = entry.prefill?.review,
            issue = fields.issue,
        )
    }

    /** Se ofrece lo activo y, al editar, lo que ya tenía [original] aunque esté archivado. */
    private fun sideState(
        name: String,
        isOrigin: Boolean,
        fields: SideFields,
        options: SideOptions,
        original: Movement?,
    ): TransferSideUiState {
        val type = if (isOrigin) CategoryType.EXPENSE else CategoryType.INCOME
        val offered = options.categories.orEmpty().filter {
            it.type == type && (it.status == CategoryStatus.ACTIVE || it.id == original?.categoryId)
        }
        val category = offered.firstOrNull { it.id == fields.categoryId }
        val tags = category?.tags.orEmpty().filter { it.status == TagStatus.ACTIVE || it.id == original?.tagId }.sortedBy { it.displayOrder }
        val methods = options.paymentMethods.orEmpty().filter {
            it.status == PaymentMethodStatus.ACTIVE || it.id == original?.paymentMethodId
        }
        return TransferSideUiState(
            familyName = name,
            categories = offered,
            categoryId = category?.id,
            tags = tags,
            tagId = fields.tagId?.takeIf { id -> tags.any { it.id == id } },
            paymentMethods = methods,
            paymentMethodId = fields.paymentMethodId?.takeIf { id -> methods.any { it.id == id } }
                ?: if (isEditing || !fields.proposesPaymentMethod) null else TransferPaymentMethod.propose(methods, options.lastUsedPaymentMethodId),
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

    // Al editar, la moneda de la transferencia; si la familia cambió la suya, el backend lo rechaza.
    private fun Fields.currency(): String? =
        original?.own?.amount?.currency?.takeIf { Money.isKnown(it) } ?: familyCurrency

    private fun Fields.digits(): Int = currency()?.let { Money.fractionDigitsOf(it) } ?: 0

    private fun Fields.isLoaded() = loadFailure == null && !awaitingLast && (!isEditing || original != null)

    private fun amountPreview(fields: Fields): Money? {
        val currency = fields.currency() ?: return null
        if (!MoneyInput.isExpression(fields.amountText)) return null
        return (MoneyInput.evaluate(fields.amountText, fields.digits()) as? AmountEvaluation.Value)?.let { Money(it.amountMinor, currency) }
    }

    private fun Transfer.toFields() = Fields(
        direction = own.transfer?.direction ?: TransferDirection.OUT,
        counterpartId = own.transfer?.counterpartFamilyId,
        amountText = MoneyInput.format(own.amount.amountMinor, Money.fractionDigitsOf(own.amount.currency)),
        title = own.title,
        note = own.note.orEmpty(),
        date = own.date,
        own = SideFields(own.categoryId, own.tagId, own.paymentMethodId),
        counterpart = SideFields(counterpart.categoryId, counterpart.tagId, counterpart.paymentMethodId),
        original = this,
    )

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
        // La categoría que se rellenó sola no es un cambio de la persona.
        counterpart = counterpart.withoutErrors().let {
            if (filledCategory == CategoryChange(it.categoryId.orEmpty(), it.tagId)) it.withoutCategory() else it
        },
    )

    /** Lo que se guarda, ya validado. */
    private class Valid(
        val counterpartFamilyId: String,
        val amount: Money,
        val title: String,
        val note: String?,
        val date: LocalDate,
        val own: TransferSideInput,
        val counterpart: TransferSideInput,
    )

    /** Opciones de una familia tal como llegan de los repositorios; nulas mientras no hay datos. */
    private data class SideOptions(
        val familyId: String?,
        val categories: List<Category>? = null,
        val paymentMethods: List<PaymentMethod>? = null,
        val lastUsedPaymentMethodId: String? = null,
        val refreshFailed: Boolean = false,
    )

    /** Lo elegido por la persona; sin medio elegido, el estado propone uno (P-10), salvo con [proposesPaymentMethod] falso. */
    private data class SideFields(
        val categoryId: String? = null,
        val tagId: String? = null,
        val paymentMethodId: String? = null,
        /** Falso en una frecuente: un medio archivado queda vacío (RF-20). */
        val proposesPaymentMethod: Boolean = true,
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
        /** La transferencia que se edita, tal como está guardada; nula en un alta o mientras se lee. */
        val original: Transfer? = null,
        /** Aún no se han leído los datos de la última de una frecuente. */
        val awaitingLast: Boolean = false,
        /** No se pudo leer, o ya no se puede editar. */
        val loadFailure: TransferFailure? = null,
        /** Por qué la sugerencia no trae la otra familia (RF-16); nulo al elegirla. */
        val issue: TransferIssue? = null,
        /** Lo que se rellenó con la última transferencia igual (RF-15). */
        val filledCategory: CategoryChange? = null,
    )

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
