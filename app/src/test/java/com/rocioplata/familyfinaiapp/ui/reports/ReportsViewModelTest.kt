package com.rocioplata.familyfinaiapp.ui.reports

import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementsData
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsData
import com.rocioplata.familyfinaiapp.domain.reports.ComparisonStatus
import com.rocioplata.familyfinaiapp.domain.reports.GroupKey
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import com.rocioplata.familyfinaiapp.domain.reports.TrendValue
import com.rocioplata.familyfinaiapp.ui.movements.FakeCategories
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
import com.rocioplata.familyfinaiapp.ui.movements.FakeMembers
import com.rocioplata.familyfinaiapp.ui.movements.FakeMovements
import com.rocioplata.familyfinaiapp.ui.movements.FakePaymentMethods
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ReportsViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    // Hoy es el 4 de diciembre de 2026.
    private val dates = MovementDates(Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneId.of("UTC")))
    private val dec = YearMonth.of(2026, 12)
    private val nov = YearMonth.of(2026, 11)

    private val movements = FakeMovements()
    private val categories = FakeCategories()
    private val paymentMethods = FakePaymentMethods()
    private val connectivity = FakeConnectivity()
    private val members = FakeMembers()
    private var insufficientRole = 0

    private val categoryList = listOf(
        Category("c-food", CategoryType.EXPENSE, "Comida", null, CategoryStatus.ACTIVE, emptyList()),
        Category("c-salary", CategoryType.INCOME, "Sueldo", null, CategoryStatus.ACTIVE, emptyList()),
    )
    private val methodList = listOf(PaymentMethod("m-cash", "Efectivo", PaymentMethodStatus.ACTIVE))

    private fun mov(
        amount: Long,
        month: YearMonth = dec,
        type: MovementType = MovementType.EXPENSE,
        currency: String = "CLP",
    ) = Movement(
        id = "m-$amount-$month", type = type, amount = Money(amount, currency),
        categoryId = if (type == MovementType.EXPENSE) "c-food" else "c-salary", tagId = null,
        paymentMethodId = "m-cash", title = "x", note = null, date = month.atDay(2), recordedBy = "u-1",
        createdAt = Instant.EPOCH,
    )

    /** El orden de descarga: del elegido hacia atrás (el comparado es el anterior). */
    private fun sixMonthsTo(month: YearMonth) = (0L..5L).map { month.minusMonths(it) }

    private fun publishCatalogs() {
        categories.data.value = CategoriesData(categoryList)
        paymentMethods.data.value = PaymentMethodsData(methodList)
    }

    private fun publish(month: YearMonth, vararg rows: Movement, isStale: Boolean = false) {
        movements.flowOf(month).value = MovementsData(rows.toList(), isStale)
    }

    private fun TestScope.viewModel(): ReportsViewModel {
        val viewModel = ReportsViewModel(
            movements, categories, paymentMethods, members, "f-1", "CLP", "u-1", dates, connectivity,
            onInsufficientRole = { insufficientRole++ },
        )
        backgroundScope.launch { viewModel.uiState.first { false } }
        advanceUntilIdle()
        return viewModel
    }

    private val ReportsViewModel.content get() = uiState.value.content as ReportsContentState.Content
    private val ReportsViewModel.total get() = content.report.total.amountMinor

    @Test
    fun abreElMesEnCursoConGastosPorCategoria() = runTest {
        publishCatalogs()
        publish(dec, mov(100), mov(900, type = MovementType.INCOME))

        val viewModel = viewModel()
        val state = viewModel.uiState.value

        assertEquals(dec, state.month)
        assertTrue(state.isCurrentMonth)
        assertFalse(state.canGoNext)
        assertEquals(MovementType.EXPENSE, state.type)
        assertEquals(ReportGrouping.CATEGORY, state.grouping)
        assertEquals(100L, viewModel.total)
        assertEquals(listOf(GroupKey.OfCategory("c-food")), viewModel.content.report.groups.map { it.key })
        assertEquals(sixMonthsTo(dec), movements.refreshed)
        assertEquals(1, categories.refreshes)
        assertEquals(1, paymentMethods.refreshes)
    }

    @Test
    fun cambiarTipoYAgrupacionRecalculaSinVolverADescargar() = runTest {
        publishCatalogs()
        publish(dec, mov(100), mov(900, type = MovementType.INCOME))
        val viewModel = viewModel()

        viewModel.selectType(MovementType.INCOME)
        viewModel.selectGrouping(ReportGrouping.PAYMENT_METHOD)
        advanceUntilIdle()

        assertEquals(900L, viewModel.total)
        assertEquals(listOf(GroupKey.OfPaymentMethod("m-cash")), viewModel.content.report.groups.map { it.key })
        assertEquals(sixMonthsTo(dec), movements.refreshed)
    }

    @Test
    fun navegaEntreMesesSinPasarDelActual() = runTest {
        publishCatalogs()
        publish(dec, mov(100))
        publish(nov, mov(70, nov))
        val viewModel = viewModel()

        viewModel.nextMonth()
        viewModel.previousMonth()
        advanceUntilIdle()

        assertEquals(nov, viewModel.uiState.value.month)
        assertTrue(viewModel.uiState.value.canGoNext)
        assertEquals(70L, viewModel.total)

        viewModel.goToCurrentMonth()
        advanceUntilIdle()
        assertEquals(dec, viewModel.uiState.value.month)
        assertEquals(100L, viewModel.total)
        assertEquals(sixMonthsTo(dec) + sixMonthsTo(nov) + sixMonthsTo(dec), movements.refreshed)
    }

    @Test
    fun mesSinDatosYRefrescoFallidoEsError_yReintentarRecupera() = runTest {
        publishCatalogs()
        movements.onRefresh = { MovementResult.Failure(MovementFailure.Network) }
        val viewModel = viewModel()
        assertEquals(ReportsContentState.Error, viewModel.uiState.value.content)

        movements.onRefresh = {
            publish(dec, mov(5))
            MovementResult.Success(Unit)
        }
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(5L, viewModel.total)
    }

    @Test
    fun conCopiaSeMuestraAunqueFalleElRefresco_marcadaSiEsAntigua() = runTest {
        publishCatalogs()
        publish(dec, mov(100), isStale = true)
        movements.onRefresh = { MovementResult.Failure(MovementFailure.Network) }

        val viewModel = viewModel()

        assertEquals(100L, viewModel.total)
        assertTrue(viewModel.content.isStale)
        assertFalse(viewModel.content.isRefreshing)
    }

    @Test
    fun sinCatalogosEsErrorSoloSiSuDescargaFallo() = runTest {
        publish(dec, mov(100))
        categories.refreshFails = true
        val viewModel = viewModel()
        assertEquals(ReportsContentState.Error, viewModel.uiState.value.content)

        categories.refreshFails = false
        publishCatalogs()
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(100L, viewModel.total)
    }

    @Test
    fun monedasMezcladasEsError() = runTest {
        publishCatalogs()
        publish(dec, mov(100), mov(5, currency = "USD"))

        assertEquals(ReportsContentState.Error, viewModel().uiState.value.content)
    }

    @Test
    fun comoMuchoTresMesesDescargandoALaVez_yElRestoEsperaTurno() = runTest {
        publishCatalogs()
        val gate = CompletableDeferred<Unit>()
        movements.gate = gate
        val viewModel = viewModel()

        repeat(4) { viewModel.previousMonth() }
        advanceUntilIdle()

        assertEquals(3, movements.refreshed.size)
        assertEquals(ReportsContentState.Loading, viewModel.uiState.value.content)
        gate.complete(Unit)
        advanceUntilIdle()
        // De julio a diciembre del gráfico inicial y los seis del último mes mostrado.
        assertEquals(10, movements.refreshed.distinct().size)
    }

    @Test
    fun recuperarLaConexionVuelveADescargar_noLaPrimeraEmision() = runTest {
        publishCatalogs()
        connectivity.flow.emit(true)
        viewModel()
        assertEquals(6, movements.refreshed.size)

        connectivity.flow.emit(false)
        connectivity.flow.emit(true)
        advanceUntilIdle()

        assertEquals(12, movements.refreshed.size)
    }

    @Test
    fun rechazoPorPertenenciaAvisa() = runTest {
        publishCatalogs()
        movements.onRefresh = { MovementResult.Failure(MovementFailure.NotAllowed) }

        viewModel()

        // Se rechazan todos los meses, pero se avisa una sola vez.
        assertEquals(1, insufficientRole)
    }

    // --- Filtros (RF-04, CA-04, CA-11) ---

    private val filterCategories = listOf(
        Category(
            "c-food", CategoryType.EXPENSE, "Comida", null, CategoryStatus.ACTIVE,
            listOf(Tag("t-super", "Súper", TagStatus.ACTIVE, 0), Tag("t-old", "Vieja", TagStatus.DEPRECATED, 1)),
        ),
        Category(
            "c-bus", CategoryType.EXPENSE, "Transporte", null, CategoryStatus.ACTIVE,
            listOf(Tag("t-metro", "Metro", TagStatus.ACTIVE, 0)),
        ),
        Category("c-gone", CategoryType.EXPENSE, "Antigua", null, CategoryStatus.DEPRECATED, emptyList()),
        Category("c-salary", CategoryType.INCOME, "Sueldo", null, CategoryStatus.ACTIVE, emptyList()),
    )

    private fun publishFilterData() {
        categories.data.value = CategoriesData(filterCategories)
        paymentMethods.data.value = PaymentMethodsData(methodList)
        publish(
            dec,
            mov(100).copy(id = "a", categoryId = "c-food", tagId = "t-super"),
            mov(40).copy(id = "b", categoryId = "c-bus", tagId = "t-metro", paymentMethodId = null),
        )
    }

    private val ReportsViewModel.options get() = uiState.value.filterOptions

    @Test
    fun ofreceLoActivoYLoArchivadoSoloSiTieneMontos() = runTest {
        publishFilterData()
        val viewModel = viewModel()

        assertEquals(listOf("c-food", "c-bus"), viewModel.options.categories.map { it.id })
        assertEquals(listOf("t-super", "t-metro", null), viewModel.options.tags.map { it.id })
        assertEquals(listOf("m-cash", null), viewModel.options.paymentMethods.map { it.id })

        publish(dec, mov(9).copy(categoryId = "c-gone"), mov(1).copy(categoryId = "c-food", tagId = "t-old"))
        advanceUntilIdle()

        assertEquals(listOf("c-food", "c-bus", "c-gone"), viewModel.options.categories.map { it.id })
        assertEquals(listOf("t-super", "t-metro", "t-old", null), viewModel.options.tags.map { it.id })
    }

    @Test
    fun seleccionMultipleYQuitarTodo() = runTest {
        publishFilterData()
        val viewModel = viewModel()

        viewModel.toggleCategory("c-food")
        viewModel.toggleCategory("c-bus")
        viewModel.togglePaymentMethod(null)
        advanceUntilIdle()

        assertEquals(40L, viewModel.total)
        assertEquals(3, viewModel.options.selectedCount)

        viewModel.togglePaymentMethod(null)
        advanceUntilIdle()
        assertEquals(140L, viewModel.total)

        viewModel.clearFilters()
        advanceUntilIdle()
        assertEquals(0, viewModel.options.selectedCount)
    }

    @Test
    fun elegirCategoriasPodaLasEtiquetasDeOtras() = runTest {
        publishFilterData()
        val viewModel = viewModel()
        viewModel.toggleTag("t-super")
        viewModel.toggleTag("t-metro")
        viewModel.toggleTag(null)
        advanceUntilIdle()

        viewModel.toggleCategory("c-bus")
        advanceUntilIdle()

        assertEquals(listOf("t-metro", null), viewModel.options.tags.map { it.id })
        assertTrue(viewModel.options.tags.all { it.isSelected })
        // Al quitar la categoría, lo podado no vuelve.
        viewModel.toggleCategory("c-bus")
        advanceUntilIdle()
        assertFalse(viewModel.options.tags.first { it.id == "t-super" }.isSelected)
    }

    @Test
    fun cambiarDeTipoQuitaCategoriasYEtiquetas_yConservaElMedio() = runTest {
        publishFilterData()
        val viewModel = viewModel()
        viewModel.toggleCategory("c-food")
        viewModel.toggleTag(null)
        viewModel.togglePaymentMethod("m-cash")

        viewModel.selectType(MovementType.INCOME)
        advanceUntilIdle()

        assertEquals(1, viewModel.options.selectedCount)
        assertTrue(viewModel.options.paymentMethods.first { it.id == "m-cash" }.isSelected)
        assertEquals(listOf("c-salary"), viewModel.options.categories.map { it.id })
    }

    @Test
    fun unValorEliminadoSaleDelFiltro_yElMesSeCambiaConservandolo() = runTest {
        publishFilterData()
        publish(nov, mov(7, nov))
        val viewModel = viewModel()
        viewModel.toggleCategory("c-bus")
        viewModel.previousMonth()
        advanceUntilIdle()
        assertEquals(0L, viewModel.total)
        assertTrue(viewModel.content.report.isFilterEmpty)

        categories.data.value = CategoriesData(filterCategories.filterNot { it.id == "c-bus" })
        advanceUntilIdle()

        assertEquals(0, viewModel.options.selectedCount)
        assertEquals(7L, viewModel.total)
    }

    @Test
    fun laHojaDeFiltrosSeAbreYCierra() = runTest {
        publishFilterData()
        val viewModel = viewModel()

        viewModel.openFilters()
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.isFilterSheetOpen)

        viewModel.closeFilters()
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.isFilterSheetOpen)
    }

    // --- Movimientos de un monto (RF-05, CA-05, CA-09) ---

    private val ReportsViewModel.list get() = uiState.value.amountList!!
    private val ReportsViewModel.listedIds get() = list.days.flatMap { day -> day.rows.map { it.id } }

    @Test
    fun tocarElTotalOUnGrupoListaLoQueLoSuma_conLosFiltros() = runTest {
        publishFilterData()
        val viewModel = viewModel()
        assertEquals(1, members.refreshes)

        viewModel.openAmount(null)
        advanceUntilIdle()
        assertEquals(setOf("a", "b"), viewModel.listedIds.toSet())
        assertEquals(140L, viewModel.list.total.amountMinor)

        viewModel.closeAmount()
        viewModel.toggleCategory("c-bus")
        advanceUntilIdle()
        viewModel.openAmount(viewModel.content.report.groups.single())
        advanceUntilIdle()

        assertEquals(listOf("b"), viewModel.listedIds)
        assertEquals(GroupKey.OfCategory("c-bus"), viewModel.list.group?.key)
        assertEquals(40L, viewModel.list.total.amountMinor)

        viewModel.closeAmount()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.amountList)
        assertEquals(1, viewModel.options.selectedCount)
    }

    @Test
    fun alEditarOEliminarLaListaSeActualiza_yPuedeQuedarVacia() = runTest {
        publishFilterData()
        val viewModel = viewModel()
        val food = viewModel.content.report.groups.first { it.key == GroupKey.OfCategory("c-food") }
        viewModel.openAmount(food)
        advanceUntilIdle()

        publish(dec, mov(250).copy(id = "a", categoryId = "c-food"))
        advanceUntilIdle()
        assertEquals(250L, viewModel.list.total.amountMinor)

        publish(dec)
        advanceUntilIdle()

        assertTrue(viewModel.list.days.isEmpty())
        assertEquals(0L, viewModel.list.total.amountMinor)
        assertEquals("Comida", viewModel.list.group?.name)
    }

    @Test
    fun cadaMontoAbiertoEmpiezaArriba() = runTest {
        publishFilterData()
        val viewModel = viewModel()
        viewModel.openAmount(null)
        val first = viewModel.amountListState

        viewModel.closeAmount()
        viewModel.openAmount(null)

        assertTrue(first !== viewModel.amountListState)
    }

    // --- Comparación (RF-06, CA-06, CA-07, CA-09) ---

    private val oct = YearMonth.of(2026, 10)
    private val sep = YearMonth.of(2026, 9)
    private val ReportsViewModel.compared get() = uiState.value.comparedMonth
    private val ReportsViewModel.comparison get() = content.report.comparison as ComparisonStatus.Available

    @Test
    fun comparaPorDefectoConElAnterior_yLoSigueAlCambiarDeMes() = runTest {
        publishCatalogs()
        publish(nov, mov(300, nov))
        publish(oct, mov(200, oct))
        val viewModel = viewModel()
        assertEquals(nov, viewModel.compared)
        assertFalse(viewModel.uiState.value.canGoNextCompared)

        viewModel.previousMonth()
        advanceUntilIdle()

        assertEquals(oct, viewModel.compared)
        assertEquals(100L, viewModel.comparison.total.difference.amountMinor)
        assertNull(viewModel.comparison.lastDay)
    }

    @Test
    fun elMesElegidoParaCompararSeMantiene_hastaCoincidirConElMostrado() = runTest {
        publishCatalogs()
        val viewModel = viewModel()
        viewModel.previousComparedMonth()
        viewModel.previousComparedMonth()
        advanceUntilIdle()
        assertEquals(sep, viewModel.compared)
        assertTrue(sep in movements.refreshed)

        viewModel.previousMonth()
        advanceUntilIdle()
        assertEquals(sep, viewModel.compared)

        viewModel.previousMonth()
        viewModel.previousMonth()
        advanceUntilIdle()
        assertEquals(sep, viewModel.uiState.value.month)
        assertEquals(sep.minusMonths(1), viewModel.compared)
    }

    @Test
    fun elSelectorDelComparadoSaltaElMesElegidoYNoPasaDelActual() = runTest {
        publishCatalogs()
        val viewModel = viewModel()
        viewModel.previousMonth()
        advanceUntilIdle()
        assertEquals(oct, viewModel.compared)
        assertTrue(viewModel.uiState.value.canGoNextCompared)

        viewModel.nextComparedMonth()
        advanceUntilIdle()
        assertEquals(dec, viewModel.compared)
        assertFalse(viewModel.uiState.value.canGoNextCompared)
        viewModel.nextComparedMonth()

        viewModel.previousComparedMonth()
        advanceUntilIdle()
        assertEquals(oct, viewModel.compared)
    }

    @Test
    fun conElMesEnCursoSeComparaHastaHoy_enTotalYGrupos() = runTest {
        publishFilterData()
        publish(
            nov,
            mov(60, nov).copy(id = "n1", categoryId = "c-food"),
            mov(500, nov).copy(id = "n2", categoryId = "c-food", date = nov.atDay(20)),
            mov(25, nov).copy(id = "n3", categoryId = "c-gone"),
        )
        val viewModel = viewModel()

        assertEquals(4, viewModel.comparison.lastDay)
        assertEquals(85L, viewModel.comparison.total.compared.amountMinor)
        val groups = viewModel.content.report.groups.associateBy { it.key }
        assertEquals(60L, groups.getValue(GroupKey.OfCategory("c-food")).comparison?.compared?.amountMinor)
        // Solo está en el comparado, y es una categoría archivada: aparece y se puede filtrar.
        assertEquals(0L, groups.getValue(GroupKey.OfCategory("c-gone")).amount.amountMinor)
        assertTrue(viewModel.options.categories.any { it.id == "c-gone" && it.isArchived })
    }

    @Test
    fun alEditarElMesComparadoSeActualizaLaComparacion() = runTest {
        publishCatalogs()
        publish(dec, mov(100))
        publish(nov, mov(70, nov))
        val viewModel = viewModel()
        assertEquals(30L, viewModel.comparison.total.difference.amountMinor)

        publish(nov)
        advanceUntilIdle()

        assertEquals(100L, viewModel.comparison.total.difference.amountMinor)
        assertNull(viewModel.comparison.total.variation)
    }

    @Test
    fun mesComparadoSinDatos_cargandoLuegoSinDatos_yReintentarRecupera() = runTest {
        publishCatalogs()
        publish(dec, mov(100))
        val gate = CompletableDeferred<Unit>()
        movements.gate = gate
        movements.onRefresh = { MovementResult.Failure(MovementFailure.Network) }
        val viewModel = viewModel()

        assertEquals(ComparisonStatus.NoData, viewModel.content.report.comparison)
        assertTrue(viewModel.content.isComparisonLoading)

        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.content.isComparisonLoading)
        assertEquals(100L, viewModel.total)

        movements.onRefresh = {
            if (it == nov) publish(nov, mov(70, nov))
            MovementResult.Success(Unit)
        }
        viewModel.retry()
        advanceUntilIdle()

        assertEquals(70L, viewModel.comparison.total.compared.amountMinor)
    }

    @Test
    fun mesComparadoEnOtraMonedaNoSeCompara_yCopiaAntiguaSeAvisa() = runTest {
        publishCatalogs()
        publish(dec, mov(100))
        publish(nov, mov(70, nov, currency = "USD"), isStale = true)

        val viewModel = viewModel()

        assertEquals(ComparisonStatus.OtherCurrency, viewModel.content.report.comparison)
        assertTrue(viewModel.content.isStale)
    }

    // --- Gráfico (RF-07, CA-08, CA-09, CA-10) ---

    private val jul = YearMonth.of(2026, 7)
    private val ReportsViewModel.trend get() = content.trend
    private fun ReportsViewModel.valueOf(month: YearMonth) =
        (trend.points.single { it.month == month }.value as? TrendValue.Amount)?.amount?.amountMinor

    @Test
    fun elGraficoMuestraSeisODoceMesesHastaElElegido() = runTest {
        publishCatalogs()
        publish(dec, mov(100))
        publish(nov, mov(70, nov))
        publish(jul)
        val viewModel = viewModel()

        assertEquals(sixMonthsTo(dec).reversed(), viewModel.trend.points.map { it.month })
        assertEquals(100L, viewModel.valueOf(dec))
        assertEquals(70L, viewModel.valueOf(nov))
        assertEquals(0L, viewModel.valueOf(jul))
        assertTrue(viewModel.trend.points.last().isPartial)
        assertFalse(viewModel.trend.points.first().isPartial)

        viewModel.selectTrendRange(TrendRange.TWELVE)
        advanceUntilIdle()

        assertEquals(TrendRange.TWELVE, viewModel.uiState.value.trendRange)
        assertEquals(12, viewModel.trend.points.size)
        assertEquals(dec.minusMonths(11), viewModel.trend.points.first().month)
        assertTrue(dec.minusMonths(11) in movements.refreshed)
    }

    @Test
    fun elGraficoSigueLosFiltrosYLasEdiciones_noLaAgrupacion() = runTest {
        publishFilterData()
        publish(nov, mov(30, nov).copy(id = "n1", categoryId = "c-bus"), mov(5, nov).copy(id = "n2", categoryId = "c-gone"))
        val viewModel = viewModel()
        assertEquals(35L, viewModel.valueOf(nov))

        viewModel.toggleCategory("c-bus")
        viewModel.selectGrouping(ReportGrouping.PAYMENT_METHOD)
        advanceUntilIdle()
        assertEquals(40L, viewModel.valueOf(dec))
        assertEquals(30L, viewModel.valueOf(nov))

        publish(nov)
        advanceUntilIdle()
        assertEquals(0L, viewModel.valueOf(nov))
    }

    @Test
    fun loArchivadoConMontosEnUnMesDelGraficoSePuedeFiltrar() = runTest {
        publishFilterData()
        publish(jul, mov(5, jul).copy(categoryId = "c-gone"))

        val viewModel = viewModel()

        assertTrue(viewModel.options.categories.any { it.id == "c-gone" })
    }

    @Test
    fun elDesgloseNoEsperaAlGrafico_yLoQueFaltaSeSenala() = runTest {
        publishCatalogs()
        publish(dec, mov(100))
        val gate = CompletableDeferred<Unit>()
        movements.gate = gate
        movements.onRefresh = { MovementResult.Failure(MovementFailure.Network) }
        val viewModel = viewModel()

        assertEquals(100L, viewModel.total)
        assertTrue(jul in viewModel.trend.loadingMonths)
        assertFalse(viewModel.trend.hasMissingMonths)

        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(viewModel.trend.loadingMonths.isEmpty())
        assertTrue(viewModel.trend.hasMissingMonths)
        assertNull(viewModel.valueOf(jul))
        assertEquals(100L, viewModel.valueOf(dec))
    }
}
