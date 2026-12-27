package com.rocioplata.familyfinaiapp.ui.transfers

import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
import com.rocioplata.familyfinaiapp.domain.ai.TransferIssue
import com.rocioplata.familyfinaiapp.ui.movements.ReviewReference
import com.rocioplata.familyfinaiapp.ui.movements.SuggestionReview
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.money.AmountOperator
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import com.rocioplata.familyfinaiapp.domain.movements.CategoryChange
import com.rocioplata.familyfinaiapp.domain.movements.DateError
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.movements.NoteUpdate
import com.rocioplata.familyfinaiapp.domain.movements.TitleError
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.movements.TransferLink
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsData
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsRepository
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferChanges
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideChange
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideInput
import com.rocioplata.familyfinaiapp.domain.transfers.TransfersRepository
import com.rocioplata.familyfinaiapp.ui.movements.FakeCategories
import com.rocioplata.familyfinaiapp.ui.movements.FakeMovements
import com.rocioplata.familyfinaiapp.ui.movements.FakePaymentMethods
import com.rocioplata.familyfinaiapp.ui.movements.FormOptionsState
import com.rocioplata.familyfinaiapp.ui.movements.MovementDraft
import com.rocioplata.familyfinaiapp.ui.movements.TransferEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class TransferFormViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val dates = MovementDates(Clock.fixed(Instant.parse("2026-11-16T15:00:00Z"), ZoneId.of("UTC")))
    private val today = LocalDate.of(2026, 11, 16)

    private val personal = Family("f-1", "Personal", FamilyRole.OWNER, "CLP")
    private val casa = Family("f-2", "Casa", FamilyRole.MEMBER, "CLP")
    private val viaje = Family("f-3", "Viaje", FamilyRole.OWNER, "USD")
    private val campo = Family("f-4", "Campo", FamilyRole.OWNER, "CLP")

    private fun category(family: String, type: CategoryType, status: CategoryStatus = CategoryStatus.ACTIVE) = Category(
        "$family-$type-$status", type, "$type", null, status,
        listOf(Tag("$family-$type-tag", "tag", TagStatus.ACTIVE, 0), Tag("$family-$type-old", "old", TagStatus.DEPRECATED, 1)),
    )

    private fun method(family: String, name: String, status: PaymentMethodStatus = PaymentMethodStatus.ACTIVE) =
        PaymentMethod("$family-$name", name, status)

    /** Datos y respuestas de cada familia por separado: los dobles compartidos solo tienen una. */
    private inner class World {
        val categories = listOf("f-1", "f-2", "f-3", "f-4").associateWith { id ->
            FakeCategories().apply {
                data.value = CategoriesData(
                    CategoryType.entries.flatMap { listOf(category(id, it), category(id, it, CategoryStatus.DEPRECATED)) },
                )
            }
        }
        val methods = categories.keys.associateWith { id ->
            FakePaymentMethods().apply {
                data.value = PaymentMethodsData(
                    listOf(
                        method(id, "Efectivo"), method(id, "Transferencia"),
                        method(id, "Vieja", PaymentMethodStatus.DEPRECATED),
                    ),
                )
            }
        }
        val refreshedMonths = mutableListOf<Pair<String, YearMonth>>()
        val lastUsed = mutableMapOf<String, String>()
        val movements = object : MovementsRepository by FakeMovements() {
            override suspend fun refresh(familyId: String, month: YearMonth): MovementResult<Unit> {
                refreshedMonths += familyId to month
                return MovementResult.Success(Unit)
            }
            override suspend fun lastUsedPaymentMethodId(familyId: String): String? = lastUsed[familyId]
            override fun movement(familyId: String, movementId: String) = flowOf(storedTransfer().own)
        }
        val categoriesRepository = object : CategoriesRepository by FakeCategories() {
            override fun categories(familyId: String) = categories.getValue(familyId).data
            override suspend fun refresh(familyId: String) = categories.getValue(familyId).refresh(familyId)
        }
        val methodsRepository = object : PaymentMethodsRepository by FakePaymentMethods() {
            override fun paymentMethods(familyId: String) = methods.getValue(familyId).data
            override suspend fun refresh(familyId: String) = methods.getValue(familyId).refresh(familyId)
        }
        val transfers = FakeTransfers()
    }

    private class FakeTransfers : TransfersRepository {
        val created = mutableListOf<Pair<String, NewTransfer>>()
        var gate: CompletableDeferred<Unit>? = null
        var failure: TransferFailure? = null
        override suspend fun createTransfer(familyId: String, transfer: NewTransfer): TransferResult<Transfer> {
            created += familyId to transfer
            gate?.await()
            failure?.let { return TransferResult.Failure(it) }
            fun part(id: String, type: MovementType, side: TransferSideInput) = Movement(
                id, type, transfer.amount, side.categoryId, side.tagId, side.paymentMethodId, transfer.title, transfer.note,
                transfer.date, "u-1", Instant.EPOCH,
            )
            return TransferResult.Success(
                Transfer(transfer.id, part("a", MovementType.EXPENSE, transfer.own), part("b", MovementType.INCOME, transfer.counterpart)),
            )
        }
        var stored: TransferResult<Transfer> = TransferResult.Failure(TransferFailure.NotFound)
        val edited = mutableListOf<Triple<String, String, TransferChanges>>()
        val read = mutableListOf<Pair<String, String>>()
        override suspend fun transfer(familyId: String, transferId: String): TransferResult<Transfer> {
            read += familyId to transferId
            return stored
        }
        override suspend fun editTransfer(familyId: String, transferId: String, changes: TransferChanges): TransferResult<Unit> {
            edited += Triple(familyId, transferId, changes)
            gate?.await()
            return failure?.let { TransferResult.Failure(it) } ?: TransferResult.Success(Unit)
        }
        /** Por otra familia y sentido; sin entrada, no hay ninguna. */
        val latest = mutableMapOf<Pair<String, TransferDirection>, TransferResult<Transfer?>>()
        val latestAsked = mutableListOf<Pair<String, TransferDirection>>()
        var latestGate: CompletableDeferred<Unit>? = null
        override suspend fun latestTransfer(
            familyId: String,
            counterpartFamilyId: String,
            direction: TransferDirection,
        ): TransferResult<Transfer?> {
            latestAsked += counterpartFamilyId to direction
            latestGate?.await()
            return latest[counterpartFamilyId to direction] ?: TransferResult.Success(null)
        }
        override suspend fun deleteTransfer(familyId: String, transferId: String) = error("No se usa")
    }

    private class Rig(val vm: TransferFormViewModel) {
        val saved = mutableListOf<String>()
        val typeChanges = mutableListOf<Pair<MovementDraft, MovementType>>()
        var closed = 0
        var alreadyRegistered = 0
        var outdated = 0
        var movedMonth = 0
        var gone = 0
        val submitted = mutableListOf<NewTransfer>()
        val state get() = vm.uiState.value
    }

    private fun blank(type: MovementType = MovementType.EXPENSE) = MovementDraft(type, "", "", "", today, null, null, null)

    private fun TestScope.create(
        world: World = World(),
        draft: MovementDraft = blank(),
        own: Family = personal,
        others: List<Family> = listOf(casa, viaje, campo),
        prefill: TransferPrefill? = null,
        submitResult: TransferSubmitResult? = null,
        frequent: Proposal.MissingTransfer? = null,
    ): Rig {
        lateinit var rig: Rig
        val vm = TransferFormViewModel(
            world.transfers, world.movements, world.categoriesRepository, world.methodsRepository, own, others,
            TransferEntry("tr-1", 1, draft, prefill, frequent), dates,
            onSaved = { rig.saved += it },
            onAlreadyRegistered = { rig.alreadyRegistered++ },
            onClose = { rig.closed++ },
            onTypeChange = { d, type -> rig.typeChanges += d to type },
            onFamiliesOutdated = { rig.outdated++ },
            submit = submitResult?.let { result -> { rig.submitted += it; result } },
            onGone = { rig.gone++ },
        )
        rig = Rig(vm)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return rig
    }

    private fun TestScope.fill(rig: Rig) {
        rig.vm.onCounterpartSelect("f-2")
        advanceUntilIdle()
        rig.vm.onAmountChange("50000")
        rig.vm.onTitleChange(" Arriendo ")
        rig.vm.onCategorySelect(TransferSide.OWN, "f-1-EXPENSE-ACTIVE")
        rig.vm.onTagSelect(TransferSide.OWN, "f-1-EXPENSE-tag")
        rig.vm.onCategorySelect(TransferSide.COUNTERPART, "f-2-INCOME-ACTIVE")
        advanceUntilIdle()
    }

    // --- Familias y sentido (CA-02) ---

    @Test
    fun soloSePuedenElegirLasFamiliasConLaMismaMoneda() = runTest {
        val rig = create()

        assertEquals(listOf(true, false, true), rig.state.families.map { it.isEligible })
        rig.vm.onCounterpartSelect("f-3")
        advanceUntilIdle()
        assertNull(rig.state.counterpartId)

        rig.vm.onCounterpartSelect("f-2")
        advanceUntilIdle()
        assertEquals("f-2", rig.state.counterpartId)
        assertEquals("Personal", rig.state.origin?.familyName)
        assertEquals("Casa", rig.state.destination?.familyName)
    }

    @Test
    fun siTodasTienenOtraMoneda_noSePuedeGuardar() = runTest {
        val world = World()
        val rig = create(world, others = listOf(viaje))

        assertTrue(rig.state.noEligibleFamilies)
        assertFalse(rig.state.canSave)
        rig.vm.save()
        advanceUntilIdle()
        assertTrue(world.transfers.created.isEmpty())
    }

    @Test
    fun sinMonedaConocida_noSePuedeGuardar() = runTest {
        val rig = create(own = personal.copy(currency = null))
        assertTrue(rig.state.currencyMissing)
        assertFalse(rig.state.canSave)
    }

    @Test
    fun invertir_cambiaElSentidoYQuitaLasCategoriasPeroNoLosMediosNiLoComun() = runTest {
        val rig = create()
        fill(rig)
        rig.vm.onPaymentMethodSelect(TransferSide.COUNTERPART, "f-2-Efectivo")

        rig.vm.onInvert()
        advanceUntilIdle()

        with(rig.state) {
            assertEquals(TransferDirection.IN, direction)
            assertEquals("Casa", origin?.familyName)
            assertEquals("Personal", destination?.familyName)
            assertEquals(listOf(null, null), listOf(own.categoryId, own.tagId))
            assertNull(counterpart?.categoryId)
            assertEquals(listOf("f-1-INCOME-ACTIVE"), own.categories.map { it.id })
            assertEquals(listOf("f-2-EXPENSE-ACTIVE"), counterpart?.categories?.map { it.id })
            assertEquals("f-2-Efectivo", counterpart?.paymentMethodId)
            assertEquals("50000", amountText)
        }
    }

    @Test
    fun elegirOtraFamilia_quitaLoElegidoParaLaAnterior() = runTest {
        val rig = create()
        fill(rig)
        rig.vm.onPaymentMethodSelect(TransferSide.COUNTERPART, "f-2-Efectivo")

        rig.vm.onCounterpartSelect("f-4")
        advanceUntilIdle()

        with(rig.state.counterpart!!) {
            assertEquals("Campo", familyName)
            assertNull(categoryId)
            assertEquals("f-4-Transferencia", paymentMethodId)
        }
        assertEquals("f-1-EXPENSE-ACTIVE", rig.state.own.categoryId)
    }

    @Test
    fun cambiarDeFamiliaDuranteUnaCarga_noMezclaLosDatos() = runTest {
        val world = World()
        val late = world.categories.getValue("f-2").data.value
        world.categories.getValue("f-2").data.value = CategoriesData()
        val rig = create(world)
        rig.vm.onCounterpartSelect("f-2")
        advanceUntilIdle()
        assertEquals(FormOptionsState.Loading, rig.state.counterpart?.options)

        rig.vm.onCounterpartSelect("f-4")
        world.categories.getValue("f-2").data.value = late
        advanceUntilIdle()

        assertEquals(listOf("f-4-INCOME-ACTIVE"), rig.state.counterpart?.categories?.map { it.id })
    }

    @Test
    fun siLaFamiliaElegidaDesaparece_quedaSinElegirYSeConservaLoEscrito() = runTest {
        val rig = create()
        fill(rig)

        rig.vm.onOtherFamiliesChange(listOf(campo))
        advanceUntilIdle()

        assertNull(rig.state.counterpartId)
        assertNull(rig.state.counterpart)
        assertEquals("50000", rig.state.amountText)
        assertEquals("f-1-EXPENSE-ACTIVE", rig.state.own.categoryId)
    }

    // --- Opciones de cada bloque (CA-03, CA-30) ---

    @Test
    fun cadaBloqueOfreceSoloLoActivoDeSuFamiliaYDeSuTipo() = runTest {
        val rig = create()
        fill(rig)

        assertEquals(listOf("f-1-EXPENSE-ACTIVE"), rig.state.own.categories.map { it.id })
        assertEquals(listOf("f-1-EXPENSE-tag"), rig.state.own.tags.map { it.id })
        assertEquals(listOf("f-1-Efectivo", "f-1-Transferencia"), rig.state.own.paymentMethods.map { it.id })
        assertEquals(listOf("f-2-INCOME-ACTIVE"), rig.state.counterpart?.categories?.map { it.id })
        assertEquals(listOf("f-2-INCOME-tag"), rig.state.counterpart?.tags?.map { it.id })

        rig.vm.onCategorySelect(TransferSide.OWN, "f-2-INCOME-ACTIVE")
        rig.vm.onCategorySelect(TransferSide.OWN, "f-1-EXPENSE-DEPRECATED")
        rig.vm.onTagSelect(TransferSide.OWN, "f-1-EXPENSE-tag")
        advanceUntilIdle()
        assertEquals("f-1-EXPENSE-ACTIVE", rig.state.own.categoryId)
        assertNull("Tocar la etiqueta elegida la quita", rig.state.own.tagId)
    }

    @Test
    fun elMedioPropuesto_esTransferenciaOElUltimoUsadoDeCadaFamilia() = runTest {
        val world = World()
        world.methods.getValue("f-2").data.value = PaymentMethodsData(
            listOf(method("f-2", "Efectivo"), method("f-2", "Transferencia", PaymentMethodStatus.DEPRECATED)),
        )
        world.methods.getValue("f-4").data.value = PaymentMethodsData(listOf(method("f-4", "Efectivo")))
        world.lastUsed += mapOf("f-1" to "f-1-Efectivo", "f-2" to "f-2-Efectivo")
        val rig = create(world)

        assertEquals("f-1-Transferencia", rig.state.own.paymentMethodId)
        rig.vm.onCounterpartSelect("f-2")
        advanceUntilIdle()
        assertEquals("f-2-Efectivo", rig.state.counterpart?.paymentMethodId)
        rig.vm.onCounterpartSelect("f-4")
        advanceUntilIdle()
        assertNull(rig.state.counterpart?.paymentMethodId)
    }

    @Test
    fun siFallaLaCargaDeUnaFamilia_soloSuBloqueLoDiceYSePuedeReintentar() = runTest {
        val world = World()
        val categories = world.categories.getValue("f-2")
        val loaded = categories.data.value
        categories.data.value = CategoriesData()
        categories.refreshFails = true
        val rig = create(world)
        rig.vm.onCounterpartSelect("f-2")
        advanceUntilIdle()
        assertEquals(FormOptionsState.Error, rig.state.counterpart?.options)
        assertEquals(FormOptionsState.Ready, rig.state.own.options)

        categories.refreshFails = false
        rig.vm.retryOptions(TransferSide.COUNTERPART)
        advanceUntilIdle()
        assertEquals(2, categories.refreshes)
        categories.data.value = loaded
        advanceUntilIdle()
        assertEquals(FormOptionsState.Ready, rig.state.counterpart?.options)
    }

    @Test
    fun unaFamiliaSinCategoriasDelTipoOSinMedios_seIndica() = runTest {
        val world = World()
        world.categories.getValue("f-2").data.value = CategoriesData(listOf(category("f-2", CategoryType.EXPENSE)))
        world.methods.getValue("f-2").data.value = PaymentMethodsData(emptyList())
        val rig = create(world)
        rig.vm.onCounterpartSelect("f-2")
        advanceUntilIdle()

        assertTrue(rig.state.counterpart!!.noCategories)
        assertTrue(rig.state.counterpart!!.noPaymentMethods)
        assertFalse(rig.state.own.noCategories)
    }

    // --- Validación (CA-04) ---

    @Test
    fun conTodoVacio_avisaDeCadaCampoYNoLlama() = runTest {
        val world = World()
        world.methods.getValue("f-1").data.value = PaymentMethodsData(listOf(method("f-1", "Efectivo")))
        val rig = create(world)

        rig.vm.save()
        advanceUntilIdle()

        assertEquals(TransferFormErrors(counterpart = true, amount = AmountError.REQUIRED, title = TitleError.REQUIRED), rig.state.errors)
        assertTrue(rig.state.own.categoryError)
        assertTrue(rig.state.own.paymentMethodError)
        assertTrue(world.transfers.created.isEmpty())
        assertFalse(rig.state.isSaving)
    }

    @Test
    fun loQueFaltaEnUnaFamilia_seAvisaSoloEnSuBloque() = runTest {
        val world = World()
        val rig = create(world)
        fill(rig)
        rig.vm.onInvert()
        rig.vm.onCategorySelect(TransferSide.OWN, "f-1-INCOME-ACTIVE")

        rig.vm.save()
        advanceUntilIdle()
        assertFalse(rig.state.own.categoryError)
        assertTrue(rig.state.counterpart!!.categoryError)
        assertTrue(world.transfers.created.isEmpty())

        rig.vm.onCategorySelect(TransferSide.COUNTERPART, "f-2-EXPENSE-ACTIVE")
        advanceUntilIdle()
        assertFalse(rig.state.counterpart!!.categoryError)
    }

    @Test
    fun unaFechaFutura_seRechazaYSeConservaLaAnterior() = runTest {
        val rig = create()
        rig.vm.onDateSelect(today.plusDays(1))
        advanceUntilIdle()
        assertEquals(DateError.FUTURE, rig.state.errors.date)
        assertEquals(today, rig.state.date)
    }

    // --- Guardado (CA-06, CA-08) ---

    @Test
    fun guardar_enviaLasDosPartesConElMontoResueltoYAvisa() = runTest {
        val world = World()
        val rig = create(world)
        fill(rig)
        rig.vm.onAmountOperator(AmountOperator.PLUS)
        rig.vm.onAmountChange(rig.vm.uiState.value.amountText + "+1000")
        rig.vm.onYesterday()

        rig.vm.save()
        advanceUntilIdle()

        assertEquals(
            listOf(
                "f-1" to NewTransfer(
                    id = "tr-1",
                    direction = TransferDirection.OUT,
                    counterpartFamilyId = "f-2",
                    amount = Money(51_000, "CLP"),
                    title = "Arriendo",
                    note = null,
                    date = today.minusDays(1),
                    own = TransferSideInput("f-1-EXPENSE-ACTIVE", "f-1-EXPENSE-tag", "f-1-Transferencia"),
                    counterpart = TransferSideInput("f-2-INCOME-ACTIVE", null, "f-2-Transferencia"),
                ),
            ),
            world.transfers.created,
        )
        assertEquals(listOf("Casa"), rig.saved)
        assertEquals(0, rig.closed)
    }

    @Test
    fun pulsarVariasVeces_guardaUnaSolaVezYNoSePuedeCambiarNada() = runTest {
        val world = World()
        world.transfers.gate = CompletableDeferred()
        val rig = create(world)
        fill(rig)

        repeat(3) { rig.vm.save() }
        advanceUntilIdle()
        rig.vm.onTitleChange("Otro")
        rig.vm.onInvert()
        rig.vm.onCounterpartSelect("f-4")
        rig.vm.onTypeSelect(MovementType.INCOME)
        rig.vm.requestClose()
        advanceUntilIdle()

        assertEquals(1, world.transfers.created.size)
        assertTrue(rig.state.isSaving)
        assertEquals(" Arriendo ", rig.state.title)
        assertEquals("f-2", rig.state.counterpartId)
        assertEquals(TransferDirection.OUT, rig.state.direction)
        assertTrue(rig.typeChanges.isEmpty())
        assertFalse(rig.state.confirmingDiscard)

        world.transfers.gate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, rig.saved.size)
    }

    @Test
    fun reintentarTrasUnFalloDeRed_usaElMismoIdYConservaLoEscrito() = runTest {
        val world = World()
        world.transfers.failure = TransferFailure.Movement(MovementFailure.Network)
        val rig = create(world)
        fill(rig)

        rig.vm.save()
        advanceUntilIdle()
        assertEquals(TransferNotice(TransferFailure.Movement(MovementFailure.Network), "Casa"), rig.state.notice)
        assertEquals("f-2-INCOME-ACTIVE", rig.state.counterpart?.categoryId)

        world.transfers.failure = null
        rig.vm.save()
        advanceUntilIdle()
        assertEquals(world.transfers.created[0], world.transfers.created[1])
        assertEquals(listOf("Casa"), rig.saved)
    }

    @Test
    fun siYaSeHabiaRegistradoConOtrosDatos_avisaRefrescaLosMesesIntentadosYCierra() = runTest {
        val world = World()
        world.transfers.failure = TransferFailure.Movement(MovementFailure.Network)
        val rig = create(world)
        fill(rig)
        rig.vm.onDateSelect(LocalDate.of(2026, 10, 30))
        rig.vm.save()
        advanceUntilIdle()

        world.transfers.failure = TransferFailure.AlreadyExists
        rig.vm.onDateSelect(today)
        rig.vm.save()
        advanceUntilIdle()

        assertEquals(1, rig.alreadyRegistered)
        assertTrue(rig.saved.isEmpty())
        val october = YearMonth.of(2026, 10)
        val november = YearMonth.of(2026, 11)
        assertEquals(
            setOf("f-1" to october, "f-2" to october, "f-1" to november, "f-2" to november),
            world.refreshedMonths.toSet(),
        )
    }

    // --- Fallos (CA-19 y casos alternativos) ---

    @Test
    fun unFalloDeUnLado_quitaSoloLoSuyoYRefrescaSusOpciones() = runTest {
        val world = World()
        world.transfers.failure = TransferFailure.Side(TransferSide.COUNTERPART, MovementFailure.CategoryUnavailable)
        val rig = create(world)
        fill(rig)
        val before = world.categories.getValue("f-2").refreshes

        rig.vm.save()
        advanceUntilIdle()

        assertNull(rig.state.counterpart?.categoryId)
        assertEquals(MovementFailure.CategoryUnavailable, rig.state.counterpart?.failure)
        assertEquals("f-1-EXPENSE-ACTIVE", rig.state.own.categoryId)
        assertNull(rig.state.own.failure)
        assertEquals(before + 1, world.categories.getValue("f-2").refreshes)

        rig.vm.onCategorySelect(TransferSide.COUNTERPART, "f-2-INCOME-ACTIVE")
        advanceUntilIdle()
        assertNull(rig.state.counterpart?.failure)
    }

    @Test
    fun siYaNoPerteneceALaOtraFamilia_quedaSinElegirYSeConsultaLaCabecera() = runTest {
        val world = World()
        world.transfers.failure = TransferFailure.CounterpartNotAccessible
        val rig = create(world)
        fill(rig)

        rig.vm.save()
        advanceUntilIdle()

        assertNull(rig.state.counterpartId)
        assertEquals("Casa", rig.state.notice?.counterpartName)
        assertEquals("50000", rig.state.amountText)
        assertEquals(1, rig.outdated)
        assertEquals(0, rig.closed)
    }

    @Test
    fun siLaFamiliaDesapareceMientrasSeGuarda_seQuitaAlFallar() = runTest {
        val world = World()
        world.transfers.gate = CompletableDeferred()
        world.transfers.failure = TransferFailure.Movement(MovementFailure.Network)
        val rig = create(world)
        fill(rig)
        rig.vm.save()
        advanceUntilIdle()
        rig.vm.onOtherFamiliesChange(listOf(campo))

        world.transfers.gate?.complete(Unit)
        advanceUntilIdle()

        assertNull(rig.state.counterpartId)
        assertFalse(rig.state.isSaving)
    }

    @Test
    fun sinAccesoALaFamiliaActivaOConOtraMoneda_seConsultaLaCabecera() = runTest {
        for (failure in listOf(MovementFailure.NotAllowed, MovementFailure.CurrencyMismatch)) {
            val world = World()
            world.transfers.failure = TransferFailure.Movement(failure)
            val rig = create(world)
            fill(rig)
            rig.vm.save()
            advanceUntilIdle()
            assertEquals("$failure", 1, rig.outdated)
        }
    }

    // --- Cambio de tipo y descarte (CA-17) ---

    @Test
    fun empiezaConElBorradorYLoDevuelveAlCambiarDeTipo() = runTest {
        val draft = MovementDraft(
            MovementType.INCOME, "700", "Sueldo", "nota", today.minusDays(3), "f-1-INCOME-ACTIVE", "f-1-INCOME-tag", "f-1-Efectivo",
        )
        val rig = create(draft = draft)

        with(rig.state) {
            assertEquals(TransferDirection.IN, direction)
            assertEquals(listOf("700", "Sueldo", "nota"), listOf(amountText, title, note))
            assertEquals(today.minusDays(3), date)
            assertEquals("f-1-INCOME-ACTIVE", own.categoryId)
            assertEquals("f-1-INCOME-tag", own.tagId)
            assertEquals("f-1-Efectivo", own.paymentMethodId)
        }
        rig.vm.onTypeSelect(MovementType.EXPENSE)
        assertEquals(listOf(draft to MovementType.EXPENSE), rig.typeChanges)
    }

    @Test
    fun elMedioPropuestoNoPasaAlFormularioNormal() = runTest {
        val rig = create()
        assertEquals("f-1-Transferencia", rig.state.own.paymentMethodId)
        rig.vm.onTypeSelect(MovementType.EXPENSE)
        assertNull(rig.typeChanges.single().first.paymentMethodId)
    }

    @Test
    fun cerrar_sinCambiosSaleYConCambiosPideConfirmacion() = runTest {
        val clean = create()
        clean.vm.requestClose()
        assertEquals(1, clean.closed)

        val rig = create()
        rig.vm.onCounterpartSelect("f-2")
        rig.vm.requestClose()
        advanceUntilIdle()
        assertTrue(rig.state.confirmingDiscard)
        rig.vm.dismissDiscard()
        advanceUntilIdle()
        assertEquals("f-2", rig.state.counterpartId)
        rig.vm.requestClose()
        rig.vm.confirmDiscard()
        assertEquals(1, rig.closed)
    }

    @Test
    fun losTextosDeDepuracion_noRevelanLoEscritoNiLasFamilias() {
        val texts = "${blank().copy(title = "Arriendo", amountText = "50000")} " +
            "${TransferNotice(TransferFailure.NotFound, "Casa")}"
        for (secret in listOf("Arriendo", "50000", "Casa")) assertFalse(secret, texts.contains(secret))
    }

    // --- Edición (RF-09: CA-12, CA-13, CA-18, CA-19) ---

    /** De «Personal» a «Casa», con la categoría, la etiqueta y el medio del origen archivados. */
    private fun storedTransfer(direction: TransferDirection = TransferDirection.OUT): Transfer {
        fun link(to: TransferDirection, id: String, name: String) = TransferLink("tr-1", to, name, id, linked = true, canManage = true)
        val expense = Movement(
            "m-out", MovementType.EXPENSE, Money(50_000, "CLP"), "f-1-EXPENSE-DEPRECATED", "f-1-EXPENSE-old", "f-1-Vieja",
            "Arriendo", "nota", LocalDate.of(2026, 11, 10), "u-1", Instant.EPOCH,
            link(TransferDirection.OUT, "f-2", "Casa"),
        )
        val income = expense.copy(
            id = "m-in", type = MovementType.INCOME, categoryId = "f-2-INCOME-ACTIVE", tagId = null,
            paymentMethodId = "f-2-Efectivo", transfer = link(TransferDirection.IN, "f-1", "Personal"),
        )
        return if (direction == TransferDirection.OUT) Transfer("tr-1", expense, income) else Transfer("tr-1", income, expense)
    }

    private fun TestScope.edit(world: World, own: Family = personal, stored: Transfer? = storedTransfer()): Rig {
        if (stored != null) world.transfers.stored = TransferResult.Success(stored)
        lateinit var rig: Rig
        val vm = TransferFormViewModel(
            world.transfers, world.movements, world.categoriesRepository, world.methodsRepository, own, emptyList(),
            TransferEntry("tr-1", 1, blank()), dates,
            onSaved = { rig.saved += it },
            onAlreadyRegistered = { rig.alreadyRegistered++ },
            onClose = { rig.closed++ },
            onTypeChange = { d, type -> rig.typeChanges += d to type },
            onFamiliesOutdated = { rig.outdated++ },
            editedMovementId = "m-1",
            onMovedToAnotherMonth = { rig.movedMonth++ },
        )
        rig = Rig(vm)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return rig
    }

    @Test
    fun editar_cargaLasDosPartes_conLoArchivadoQueYaTenian() = runTest {
        val rig = edit(World())
        with(rig.state) {
            assertTrue(isEditing && canSave)
            assertEquals(TransferLoad.Ready, load)
            assertEquals(listOf("50000", "Arriendo", "nota"), listOf(amountText, title, note))
            assertEquals("Personal" to "Casa", origin?.familyName to destination?.familyName)
            assertEquals("f-1-EXPENSE-DEPRECATED", own.categoryId)
            assertEquals("f-1-EXPENSE-old", own.tagId)
            assertEquals("f-1-Vieja", own.paymentMethodId)
            assertEquals("f-2-INCOME-ACTIVE", counterpart?.categoryId)
            assertEquals("f-2-Efectivo", counterpart?.paymentMethodId)
            assertEquals(listOf("f-2-INCOME-ACTIVE"), counterpart?.categories?.map { it.id })
        }
    }

    @Test
    fun editarSinCambios_cierraSinLlamarNiPreguntar() = runTest {
        val world = World()
        val rig = edit(world)
        rig.vm.save()
        advanceUntilIdle()
        assertEquals(1, rig.closed)
        assertTrue(world.transfers.edited.isEmpty())

        val other = edit(World())
        other.vm.requestClose()
        assertEquals(1, other.closed)
    }

    @Test
    fun editarLoComun_enviaSoloEso_desdeCualquieraDeLasPartes() = runTest {
        for ((own, direction) in listOf(personal to TransferDirection.OUT, casa to TransferDirection.IN)) {
            val world = World()
            val rig = edit(world, own, storedTransfer(direction))
            assertEquals(direction, rig.state.direction)
            assertEquals("Personal", rig.state.origin?.familyName)
            rig.vm.onAmountChange("60000")
            rig.vm.onNoteChange("  ")
            rig.vm.onDateSelect(LocalDate.of(2026, 11, 12))
            rig.vm.save()
            advanceUntilIdle()

            val expected = TransferChanges(
                amount = Money(60_000, "CLP"), note = NoteUpdate.Remove, date = LocalDate.of(2026, 11, 12),
            )
            assertEquals(listOf(Triple(own.id, "tr-1", expected)), world.transfers.edited)
            assertEquals(1 to 0, rig.closed to rig.movedMonth)
        }
    }

    @Test
    fun editarUnaFamilia_noTocaLaOtra() = runTest {
        val world = World()
        val rig = edit(world)
        rig.vm.onCategorySelect(TransferSide.OWN, "f-1-EXPENSE-ACTIVE")
        rig.vm.onPaymentMethodSelect(TransferSide.OWN, "f-1-Transferencia")
        rig.vm.save()
        advanceUntilIdle()

        val expected = TransferChanges(own = TransferSideChange(CategoryChange("f-1-EXPENSE-ACTIVE", null), "f-1-Transferencia"))
        assertEquals(expected, world.transfers.edited.single().third)
    }

    @Test
    fun editar_noPermiteCambiarFamiliasSentidoNiTipo() = runTest {
        val rig = edit(World())
        val before = rig.state
        rig.vm.onInvert()
        rig.vm.onCounterpartSelect("f-4")
        rig.vm.onTypeSelect(MovementType.EXPENSE)
        rig.vm.onOtherFamiliesChange(listOf(campo))
        advanceUntilIdle()
        assertEquals(before.direction to "Casa", rig.state.direction to rig.state.counterpart?.familyName)
        assertTrue(rig.typeChanges.isEmpty())
    }

    @Test
    fun editarALaFechaDeOtroMes_cierraTambienElDetalle() = runTest {
        val rig = edit(World())
        rig.vm.onDateSelect(LocalDate.of(2026, 10, 31))
        rig.vm.save()
        advanceUntilIdle()
        assertEquals(0 to 1, rig.closed to rig.movedMonth)
    }

    @Test
    fun editarSinLasOpcionesLeidas_conservaLoQueTeniaCadaParte() = runTest {
        val world = World()
        world.categories.values.forEach { it.data.value = CategoriesData() }
        world.methods.values.forEach { it.data.value = PaymentMethodsData() }
        val rig = edit(world)
        rig.vm.onTitleChange("Alquiler")
        rig.vm.save()
        advanceUntilIdle()
        assertEquals(TransferChanges(title = "Alquiler"), world.transfers.edited.single().third)
    }

    @Test
    fun siNoSePuedeLeer_loDiceYSePuedeReintentar() = runTest {
        val world = World()
        val offline = TransferFailure.Movement(MovementFailure.Offline)
        world.transfers.stored = TransferResult.Failure(offline)
        val rig = edit(world, stored = null)
        assertEquals(TransferLoad.Failed(offline), rig.state.load)
        assertTrue((rig.state.load as TransferLoad.Failed).canRetry)
        rig.vm.save()
        assertTrue(world.refreshedMonths.isEmpty())

        world.transfers.stored = TransferResult.Success(storedTransfer())
        rig.vm.retryLoad()
        advanceUntilIdle()
        assertEquals(TransferLoad.Ready, rig.state.load)
        assertEquals("Arriendo", rig.state.title)
    }

    @Test
    fun siAlAbrirYaNoExiste_refrescaElMesDelMovimiento() = runTest {
        val world = World()
        val rig = edit(world, stored = null)
        val load = rig.state.load as TransferLoad.Failed
        assertEquals(TransferFailure.NotFound, load.failure)
        assertFalse(load.canRetry)
        assertEquals(listOf("f-1" to YearMonth.of(2026, 11)), world.refreshedMonths)
        rig.vm.requestClose()
        assertEquals(1, rig.closed)
    }

    @Test
    fun siAlGuardarYaNoExisteONoEsDeLaPersona_loDiceYNoPreguntaAlSalir() = runTest {
        for ((failure, shown, outdated) in listOf(
            Triple(TransferFailure.NotFound, TransferFailure.NotFound, 0),
            Triple(TransferFailure.NotManageable, TransferFailure.NotManageable, 1),
            Triple(TransferFailure.CounterpartNotAccessible, TransferFailure.NotManageable, 1),
        )) {
            val world = World().apply { transfers.failure = failure }
            val rig = edit(world)
            rig.vm.onAmountChange("1")
            rig.vm.save()
            advanceUntilIdle()
            assertEquals(TransferLoad.Failed(shown), rig.state.load)
            assertEquals(outdated, rig.outdated)
            assertTrue("f-1" to YearMonth.of(2026, 11) in world.refreshedMonths)
            rig.vm.requestClose()
            assertEquals(1, rig.closed)
        }
    }

    @Test
    fun editarSinConexion_conservaLoEscrito_yUnaSolaLlamadaALaVez() = runTest {
        val world = World().apply { transfers.failure = TransferFailure.Movement(MovementFailure.Offline) }
        val gate = CompletableDeferred<Unit>().also { world.transfers.gate = it }
        val rig = edit(world)
        rig.vm.onAmountChange("60000")
        rig.vm.save()
        rig.vm.save()
        advanceUntilIdle()
        assertTrue(rig.state.isSaving)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, world.transfers.edited.size)
        assertEquals("60000", rig.state.amountText)
        assertEquals(TransferFailure.Movement(MovementFailure.Offline), rig.state.notice?.failure)
        rig.vm.requestClose()
        advanceUntilIdle()
        assertTrue(rig.state.confirmingDiscard)
        assertEquals(0, rig.closed)
    }

    // --- Revisión de una sugerencia de IA (RF-14 a RF-16, T-26) ---

    private val suggested = MovementDraft(
        MovementType.EXPENSE, "50000", "Arriendo", "", today, "f-1-EXPENSE-ACTIVE", "f-1-EXPENSE-tag", null,
    )

    private fun prefill(counterpartId: String? = "f-2", issue: TransferIssue? = null, start: MovementDraft = suggested) =
        TransferPrefill(start, counterpartId, issue, SuggestionReview(ReviewReference.Text("pasé 50 mil a Casa"), false, false))

    private fun TestScope.review(
        world: World = World(),
        prefill: TransferPrefill = prefill(),
        draft: MovementDraft = prefill.start,
        others: List<Family> = listOf(casa, viaje, campo),
        result: TransferSubmitResult = TransferSubmitResult.Success,
    ) = create(world, draft, others = others, prefill = prefill, submitResult = result)

    private fun latest(category: String, tag: String?) = storedTransfer().let {
        TransferResult.Success(it.copy(counterpart = it.counterpart.copy(categoryId = category, tagId = tag)))
    }

    @Test
    fun sugerenciaResuelta_rellenaTodoYConfirmaConElIdDeLaSugerencia() = runTest {
        val world = World()
        world.transfers.latest["f-2" to TransferDirection.OUT] = latest("f-2-INCOME-ACTIVE", "f-2-INCOME-tag")
        val rig = review(world)

        with(rig.state) {
            assertEquals("f-2", counterpartId)
            assertEquals(TransferDirection.OUT, direction)
            assertEquals("50000", amountText)
            assertEquals("f-1-EXPENSE-ACTIVE", own.categoryId)
            assertEquals("f-2-INCOME-ACTIVE", counterpart?.categoryId)
            assertEquals("f-2-INCOME-tag", counterpart?.tagId)
            assertEquals("f-2-Transferencia", counterpart?.paymentMethodId)
            assertEquals(false, suggestion?.lowConfidence)
            assertNull(issue)
        }
        rig.vm.save()
        advanceUntilIdle()

        assertEquals("tr-1", rig.submitted.single().id)
        assertEquals(TransferSideInput("f-2-INCOME-ACTIVE", "f-2-INCOME-tag", "f-2-Transferencia"), rig.submitted.single().counterpart)
        assertEquals(emptyList<Any>(), world.transfers.created)
        assertEquals(listOf("Casa"), rig.saved)
    }

    @Test
    fun sinUnaAnteriorOConLaCategoriaArchivada_hayQueElegirla() = runTest {
        val cases = listOf(
            TransferResult.Success(null),
            latest("f-2-INCOME-DEPRECATED", null),
            TransferResult.Failure(TransferFailure.Movement(MovementFailure.Network)),
        )
        for (case in cases) {
            val world = World()
            world.transfers.latest["f-2" to TransferDirection.OUT] = case
            val rig = review(world)
            assertNull(rig.state.counterpart?.categoryId)

            rig.vm.save()
            advanceUntilIdle()

            assertTrue(rig.state.counterpart!!.categoryError)
            assertEquals(emptyList<Any>(), rig.submitted)
        }
    }

    @Test
    fun conLaEtiquetaArchivada_soloSeRellenaLaCategoria() = runTest {
        val world = World()
        world.transfers.latest["f-2" to TransferDirection.OUT] = latest("f-2-INCOME-ACTIVE", "f-2-INCOME-old")
        val rig = review(world)

        assertEquals("f-2-INCOME-ACTIVE", rig.state.counterpart?.categoryId)
        assertNull(rig.state.counterpart?.tagId)
    }

    @Test
    fun loElegidoAntesDeQueLlegueLaUltima_noSePisa() = runTest {
        val world = World()
        world.transfers.latestGate = CompletableDeferred()
        world.transfers.latest["f-2" to TransferDirection.OUT] = latest("f-2-INCOME-ACTIVE", "f-2-INCOME-tag")
        val rig = review(world)
        rig.vm.onCategorySelect(TransferSide.COUNTERPART, "f-2-INCOME-ACTIVE")

        world.transfers.latestGate!!.complete(Unit)
        advanceUntilIdle()

        assertEquals("f-2-INCOME-ACTIVE", rig.state.counterpart?.categoryId)
        assertNull("La etiqueta de la última no se añade a lo elegido", rig.state.counterpart?.tagId)
    }

    @Test
    fun alInvertirOElegirOtraFamilia_seBuscaLaUltimaDeEseSentidoYEsaFamilia() = runTest {
        val world = World()
        world.transfers.latest["f-2" to TransferDirection.OUT] = latest("f-2-INCOME-ACTIVE", null)
        world.transfers.latest["f-2" to TransferDirection.IN] = latest("f-2-EXPENSE-ACTIVE", "f-2-EXPENSE-tag")
        val rig = review(world)

        rig.vm.onInvert()
        advanceUntilIdle()
        assertEquals("f-2-EXPENSE-ACTIVE", rig.state.counterpart?.categoryId)
        assertEquals("f-2-EXPENSE-tag", rig.state.counterpart?.tagId)

        rig.vm.onCounterpartSelect("f-4")
        advanceUntilIdle()
        assertNull(rig.state.counterpart?.categoryId)
        assertEquals(
            listOf("f-2" to TransferDirection.OUT, "f-2" to TransferDirection.IN, "f-4" to TransferDirection.IN),
            world.transfers.latestAsked,
        )
    }

    @Test
    fun enUnAltaAMano_noSeBuscaLaUltima() = runTest {
        val world = World()
        val rig = create(world)
        fill(rig)
        rig.vm.onInvert()
        advanceUntilIdle()

        assertEquals(emptyList<Any>(), world.transfers.latestAsked)
        assertNull(rig.state.suggestion)
    }

    @Test
    fun sinResolver_quedaSinElegirConElMotivoHastaQueSeElige() = runTest {
        val rig = review(prefill = prefill(counterpartId = null, issue = TransferIssue.AMBIGUOUS_FAMILY))
        assertNull(rig.state.counterpartId)
        assertEquals(TransferIssue.AMBIGUOUS_FAMILY, rig.state.issue)

        rig.vm.save()
        advanceUntilIdle()
        assertTrue(rig.state.errors.counterpart)
        assertEquals(emptyList<Any>(), rig.submitted)

        rig.vm.onCounterpartSelect("f-2")
        advanceUntilIdle()
        assertNull(rig.state.issue)
    }

    @Test
    fun siLaFamiliaPropuestaNoSePuedeElegir_seExplica() = runTest {
        assertEquals(TransferIssue.OTHER_CURRENCY, review(prefill = prefill("f-3")).state.issue)
        val gone = review(others = listOf(campo))
        assertEquals(TransferIssue.AMBIGUOUS_FAMILY, gone.state.issue)
        assertNull(gone.state.counterpartId)
    }

    @Test
    fun cerrarSinCambios_noPideConfirmar_yConCambiosSi() = runTest {
        val world = World()
        world.transfers.latest["f-2" to TransferDirection.OUT] = latest("f-2-INCOME-ACTIVE", "f-2-INCOME-tag")
        val untouched = review(world)
        untouched.vm.requestClose()
        assertEquals("Lo que se rellenó solo no es un cambio", 1, untouched.closed)

        val changed = review(world)
        changed.vm.onTagSelect(TransferSide.COUNTERPART, null)
        advanceUntilIdle()
        changed.vm.requestClose()
        advanceUntilIdle()
        assertTrue(changed.state.confirmingDiscard)

        // Lo cambiado antes de pasar a «Transferencia» también cuenta.
        val before = review(world, draft = suggested.copy(amountText = "60000"))
        before.vm.requestClose()
        advanceUntilIdle()
        assertTrue(before.state.confirmingDiscard)
        assertEquals(0, before.closed)
    }

    @Test
    fun alConfirmar_goneYaRegistradaYUnFalloDeUnaParte() = runTest {
        val world = World()
        world.transfers.latest["f-2" to TransferDirection.OUT] = latest("f-2-INCOME-ACTIVE", null)

        val gone = review(world, result = TransferSubmitResult.Gone)
        gone.vm.save()
        advanceUntilIdle()
        assertEquals(1, gone.gone)
        assertFalse(gone.state.isSaving)

        val repeated = review(world, result = TransferSubmitResult.Failure(TransferFailure.AlreadyExists))
        repeated.vm.save()
        advanceUntilIdle()
        assertEquals(1, repeated.alreadyRegistered)

        val failure = TransferFailure.Side(TransferSide.COUNTERPART, MovementFailure.CategoryUnavailable)
        val failed = review(world, result = TransferSubmitResult.Failure(failure))
        failed.vm.save()
        advanceUntilIdle()
        assertEquals(MovementFailure.CategoryUnavailable, failed.state.counterpart?.failure)
        assertEquals("50000", failed.state.amountText)
        assertEquals(emptyList<Any>(), failed.saved)
    }

    // --- Frecuente que falta (RF-20, CA-29) ---

    private val frequent = Proposal.MissingTransfer(
        "k", "Arriendo", "Casa", "tr-old", Money(50_000, "CLP"), LocalDate.of(2026, 10, 10), 10,
    )

    /** La última, con todo activo salvo que se pidan los datos archivados de [storedTransfer]. */
    private fun last(archived: Boolean = false) = storedTransfer().let {
        if (archived) it
        else it.copy(own = it.own.copy(categoryId = "f-1-EXPENSE-ACTIVE", tagId = "f-1-EXPENSE-tag", paymentMethodId = "f-1-Efectivo"))
    }

    private fun TestScope.register(
        world: World = World(),
        stored: TransferResult<Transfer> = TransferResult.Success(last()),
        others: List<Family> = listOf(casa, viaje, campo),
    ): Rig {
        world.transfers.stored = stored
        return create(world, others = others, frequent = frequent)
    }

    @Test
    fun frecuente_empiezaConLosDatosDeLaUltimaYLaFechaDeHoy_yRegistraOtra() = runTest {
        val world = World()
        val rig = register(world)

        assertEquals(listOf("f-1" to "tr-old"), world.transfers.read)
        with(rig.state) {
            assertEquals(TransferLoad.Ready, load)
            assertFalse(isEditing)
            assertEquals(listOf("50000", "Arriendo", "nota"), listOf(amountText, title, note))
            assertEquals(today, date)
            assertEquals("Personal" to "Casa", origin?.familyName to destination?.familyName)
        }
        assertTrue("Nada se registra sin guardar", world.transfers.created.isEmpty())

        rig.vm.save()
        advanceUntilIdle()
        assertEquals(
            NewTransfer(
                "tr-1", TransferDirection.OUT, "f-2", Money(50_000, "CLP"), "Arriendo", "nota", today,
                own = TransferSideInput("f-1-EXPENSE-ACTIVE", "f-1-EXPENSE-tag", "f-1-Efectivo"),
                counterpart = TransferSideInput("f-2-INCOME-ACTIVE", null, "f-2-Efectivo"),
            ),
            world.transfers.created.single().second,
        )
        assertEquals(listOf("Casa"), rig.saved)
    }

    @Test
    fun frecuente_loArchivadoQuedaVacio_tambienElMedio() = runTest {
        val world = World()
        val rig = register(world, TransferResult.Success(last(archived = true)))

        assertEquals(listOf(null, null, null), rig.state.own.let { listOf(it.categoryId, it.tagId, it.paymentMethodId) })
        rig.vm.save()
        advanceUntilIdle()
        assertTrue(world.transfers.created.isEmpty())
        assertTrue(rig.state.own.categoryError && rig.state.own.paymentMethodError)

        // Con otra familia ya no son los datos de la última: se propone el medio, como en un alta a mano.
        rig.vm.onCounterpartSelect("f-4")
        advanceUntilIdle()
        assertEquals("f-4-Transferencia", rig.state.counterpart?.paymentMethodId)
    }

    @Test
    fun frecuente_siNoSePuedeLeer_loDiceYSePuedeReintentar() = runTest {
        val world = World()
        val offline = TransferFailure.Movement(MovementFailure.Offline)
        val rig = register(world, TransferResult.Failure(offline))
        assertEquals(TransferLoad.Failed(offline), rig.state.load)
        rig.vm.save()

        world.transfers.stored = TransferResult.Success(last())
        rig.vm.retryLoad()
        advanceUntilIdle()
        assertEquals(TransferLoad.Ready, rig.state.load)
        assertEquals("f-2", rig.state.counterpartId)
        assertTrue(world.transfers.created.isEmpty())
    }

    @Test
    fun frecuente_siLaUltimaYaNoExiste_refrescaSuMesYSale() = runTest {
        val world = World()
        val rig = register(world, TransferResult.Failure(TransferFailure.NotFound))

        assertFalse((rig.state.load as TransferLoad.Failed).canRetry)
        assertEquals(listOf("f-1" to YearMonth.of(2026, 10)), world.refreshedMonths)
        rig.vm.requestClose()
        assertEquals(1, rig.closed)
    }

    @Test
    fun frecuente_siLaOtraFamiliaYaNoSePuedeElegir_quedaSinElegir() = runTest {
        val rig = register(others = listOf(casa.copy(currency = "USD"), campo))

        assertNull(rig.state.counterpartId)
        assertNull(rig.state.counterpart)
        assertEquals("Arriendo", rig.state.title)
        assertEquals(listOf(false, true), rig.state.families.map { it.isEligible })
    }

    @Test
    fun frecuente_cerrarSinCambiosNoPregunta_yConCambiosSi() = runTest {
        val rig = register()
        rig.vm.requestClose()
        assertEquals(1, rig.closed)

        val changed = register()
        changed.vm.onAmountChange("60000")
        changed.vm.requestClose()
        advanceUntilIdle()
        assertTrue(changed.state.confirmingDiscard)
        assertEquals(0, changed.closed)
    }
}
