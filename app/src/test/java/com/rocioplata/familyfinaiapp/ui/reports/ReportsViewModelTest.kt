package com.rocioplata.familyfinaiapp.ui.reports

import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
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
import com.rocioplata.familyfinaiapp.domain.reports.GroupKey
import com.rocioplata.familyfinaiapp.domain.reports.ReportGrouping
import com.rocioplata.familyfinaiapp.ui.movements.FakeCategories
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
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

    private fun publishCatalogs() {
        categories.data.value = CategoriesData(categoryList)
        paymentMethods.data.value = PaymentMethodsData(methodList)
    }

    private fun publish(month: YearMonth, vararg rows: Movement, isStale: Boolean = false) {
        movements.flowOf(month).value = MovementsData(rows.toList(), isStale)
    }

    private fun TestScope.viewModel(): ReportsViewModel {
        val viewModel = ReportsViewModel(
            movements, categories, paymentMethods, "f-1", "CLP", dates, connectivity,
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
        assertEquals(listOf(dec), movements.refreshed)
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
        assertEquals(listOf(dec), movements.refreshed)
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
        assertEquals(listOf(dec, nov, dec), movements.refreshed)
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
        assertEquals(5, movements.refreshed.size)
    }

    @Test
    fun recuperarLaConexionVuelveADescargar_noLaPrimeraEmision() = runTest {
        publishCatalogs()
        connectivity.flow.emit(true)
        viewModel()
        assertEquals(1, movements.refreshed.size)

        connectivity.flow.emit(false)
        connectivity.flow.emit(true)
        advanceUntilIdle()

        assertEquals(2, movements.refreshed.size)
    }

    @Test
    fun rechazoPorPertenenciaAvisa() = runTest {
        publishCatalogs()
        movements.onRefresh = { MovementResult.Failure(MovementFailure.NotAllowed) }

        viewModel()

        assertEquals(1, insufficientRole)
    }
}
