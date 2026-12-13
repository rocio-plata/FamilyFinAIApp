package com.rocioplata.familyfinaiapp.ui.movements

import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodResult
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsData
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal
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
import java.time.ZoneId

/** Alta de un gasto recurrente que falta con el formulario de movimientos (T-09 de la 019, RF-08). */
@OptIn(ExperimentalCoroutinesApi::class)
class MovementFormRecurringTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    private val dates = MovementDates(Clock.fixed(Instant.parse("2026-12-12T15:00:00Z"), ZoneId.of("UTC")))
    private val today = LocalDate.of(2026, 12, 12)

    private val subs = Category(
        "c-subs", CategoryType.EXPENSE, "Suscripciones", null, CategoryStatus.ACTIVE,
        listOf(Tag("t-video", "Video", TagStatus.ACTIVE, 0), Tag("t-old", "Vieja", TagStatus.DEPRECATED, 1)),
    )
    private val oldCategory = Category("c-old", CategoryType.EXPENSE, "Vieja", null, CategoryStatus.DEPRECATED, emptyList())
    private val card = PaymentMethod("m-card", "Tarjeta", PaymentMethodStatus.ACTIVE)
    private val cash = PaymentMethod("m-cash", "Efectivo", PaymentMethodStatus.ACTIVE)
    private val oldMethod = PaymentMethod("m-old", "Antigua", PaymentMethodStatus.DEPRECATED)

    private fun recurring(
        category: Category = subs,
        tagId: String? = "t-video",
        paymentMethodId: String? = "m-card",
        amount: Money = Money(9_990, "CLP"),
    ) = Proposal.MissingRecurring(
        key = "recurring|netflix|${category.id}|2026-12", title = "Netflix", category = category, tagId = tagId,
        paymentMethodId = paymentMethodId, lastAmount = amount, usualDay = 5,
    )

    private class Rig(val movements: FakeMovements, val paymentMethods: FakePaymentMethods, val vm: MovementFormViewModel, val closed: () -> Int) {
        val state get() = vm.uiState.value
    }

    private fun TestScope.open(proposal: Proposal.MissingRecurring = recurring(), lastUsed: String? = "m-cash", currency: String = "CLP"): Rig {
        val movements = FakeMovements().apply { lastUsedPaymentMethodId = lastUsed }
        val categories = FakeCategories().apply { data.value = CategoriesData(listOf(subs, oldCategory)) }
        val paymentMethods = FakePaymentMethods().apply {
            data.value = PaymentMethodsData(listOf(card, cash, oldMethod))
            defaultResult = PaymentMethodResult.Success("m-cash")
        }
        var closed = 0
        val vm = MovementFormViewModel(
            movements, categories, paymentMethods, "f-1", currency, dates,
            onClose = { closed++ },
            prefill = MovementPrefill.fromRecurring(proposal, today),
        )
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        return Rig(movements, paymentMethods, vm) { closed }
    }

    @Test
    fun abreConLosDatosDelUltimoRegistroYLaFechaDeHoy_sinMarcasDeIa() = runTest {
        val s = open().state

        assertEquals(MovementType.EXPENSE, s.type)
        assertEquals("9990", s.amountText)
        assertEquals("Netflix", s.title)
        assertEquals("c-subs", s.categoryId)
        assertEquals("t-video", s.tagId)
        assertEquals("m-card", s.paymentMethodId)
        assertEquals(today, s.date)
        assertNull(s.suggestion)
    }

    @Test
    fun usaSuMedio_noElUltimoUsadoNiElPredeterminado() = runTest {
        val rig = open(lastUsed = "m-cash")

        assertEquals("m-card", rig.state.paymentMethodId)
        assertEquals(0, rig.paymentMethods.defaultRequests)
    }

    @Test
    fun medioArchivadoODesconocido_quedaVacio() = runTest {
        assertNull(open(recurring(paymentMethodId = "m-old")).state.paymentMethodId)
        assertNull(open(recurring(paymentMethodId = null)).state.paymentMethodId)
    }

    @Test
    fun categoriaOEtiquetaArchivadas_quedanVacias() = runTest {
        assertNull(open(recurring(category = oldCategory, tagId = null)).state.categoryId)

        val oldTag = open(recurring(tagId = "t-old")).state
        assertEquals("c-subs", oldTag.categoryId)
        assertNull(oldTag.tagId)
    }

    @Test
    fun montoEnUnidadMenor_seEscribeConLosDecimalesDeLaMoneda() = runTest {
        assertEquals("12,50", open(recurring(amount = Money(1_250, "USD")), currency = "USD").state.amountText)
    }

    @Test
    fun cerrarSinCambios_noPideConfirmar_yCambiandoAlgoSi() = runTest {
        val rig = open()
        rig.vm.requestClose()
        advanceUntilIdle()
        assertFalse(rig.state.confirmingDiscard)
        assertEquals(1, rig.closed())

        val changed = open()
        changed.vm.onPaymentMethodSelect("m-cash")
        changed.vm.requestClose()
        advanceUntilIdle()
        assertTrue(changed.state.confirmingDiscard)
    }

    @Test
    fun guardar_creaElMovimientoConLosDatosPropuestos() = runTest {
        val rig = open()

        rig.vm.save()
        advanceUntilIdle()

        assertEquals(
            listOf(NewMovement(Money(9_990, "CLP"), "c-subs", "t-video", "m-card", "Netflix", null, today)),
            rig.movements.created,
        )
        assertEquals(1, rig.closed())
    }
}
