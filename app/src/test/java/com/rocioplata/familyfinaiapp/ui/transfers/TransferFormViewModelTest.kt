package com.rocioplata.familyfinaiapp.ui.transfers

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
import com.rocioplata.familyfinaiapp.domain.movements.DateError
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.movements.TitleError
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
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
        override suspend fun transfer(familyId: String, transferId: String) = error("No se usa")
        override suspend fun editTransfer(familyId: String, transferId: String, changes: TransferChanges) = error("No se usa")
        override suspend fun deleteTransfer(familyId: String, transferId: String) = error("No se usa")
    }

    private class Rig(val vm: TransferFormViewModel) {
        val saved = mutableListOf<String>()
        val typeChanges = mutableListOf<Pair<MovementDraft, MovementType>>()
        var closed = 0
        var alreadyRegistered = 0
        var outdated = 0
        val state get() = vm.uiState.value
    }

    private fun blank(type: MovementType = MovementType.EXPENSE) = MovementDraft(type, "", "", "", today, null, null, null)

    private fun TestScope.create(
        world: World = World(),
        draft: MovementDraft = blank(),
        own: Family = personal,
        others: List<Family> = listOf(casa, viaje, campo),
    ): Rig {
        lateinit var rig: Rig
        val vm = TransferFormViewModel(
            world.transfers, world.movements, world.categoriesRepository, world.methodsRepository, own, others,
            TransferEntry("tr-1", 1, draft), dates,
            onSaved = { rig.saved += it },
            onAlreadyRegistered = { rig.alreadyRegistered++ },
            onClose = { rig.closed++ },
            onTypeChange = { d, type -> rig.typeChanges += d to type },
            onFamiliesOutdated = { rig.outdated++ },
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
}
