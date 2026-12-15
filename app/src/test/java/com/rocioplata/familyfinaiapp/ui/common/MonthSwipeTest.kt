package com.rocioplata.familyfinaiapp.ui.common

import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.unit.LayoutDirection
import com.rocioplata.familyfinaiapp.ui.common.MonthChangeDirection.Next
import com.rocioplata.familyfinaiapp.ui.common.MonthChangeDirection.Previous
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonthSwipeTest {
    private val density = 2.5f

    private fun direction(
        dxDp: Float,
        velocityDp: Float = 0f,
        isRtl: Boolean = false,
        canGoPrevious: Boolean = true,
        canGoNext: Boolean = true,
    ) = monthSwipeDirection(dxDp * density, velocityDp * density, density, isRtl, canGoPrevious, canGoNext)

    @Test
    fun haciaLaIzquierdaEsElMesSiguienteYHaciaLaDerechaElAnterior() {
        assertEquals(Next, direction(-64f))
        assertEquals(Previous, direction(64f))
    }

    @Test
    fun unGestoLentoPorDebajoDel64DpNoCambiaDeMes() {
        assertNull(direction(-63.9f))
        assertNull(direction(63.9f, velocityDp = 999f))
    }

    @Test
    fun unGestoRapidoBastaDesde24Dp() {
        assertEquals(Next, direction(-24f, velocityDp = -1_000f))
        assertEquals(Previous, direction(30f, velocityDp = 1_500f))
        assertNull(direction(-23.9f, velocityDp = -3_000f))
    }

    @Test
    fun unaVelocidadEnSentidoContrarioNoCuentaComoRapido() {
        assertNull(direction(-40f, velocityDp = 2_000f))
        assertEquals(Next, direction(-80f, velocityDp = 2_000f))
    }

    @Test
    fun sinDesplazamientoNoHayCambio() {
        assertNull(direction(0f, velocityDp = 5_000f))
    }

    @Test
    fun enUnIdiomaDeDerechaAIzquierdaLosSentidosSeInvierten() {
        assertEquals(Previous, direction(-64f, isRtl = true))
        assertEquals(Next, direction(64f, isRtl = true))
    }

    @Test
    fun respetaLosLimitesDelSelector() {
        assertNull(direction(-100f, canGoNext = false))
        assertEquals(Previous, direction(100f, canGoNext = false))
        assertNull(direction(100f, canGoPrevious = false))
    }

    // --- MonthNavigation: cambios encadenados, cancelados y sin animaciones (RF-04, RF-06) ---

    /** Reloj de fotogramas que nunca da un fotograma: la transición queda a mitad de la salida hasta cancelarse. */
    private object StoppedClock : MonotonicFrameClock {
        override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R = awaitCancellation()
    }

    private class Scale(override val scaleFactor: Float) : MotionDurationScale

    private var previous = 0
    private var next = 0

    private fun navigation(scope: CoroutineScope) = MonthNavigation(
        scope,
        canGoPrevious = mutableStateOf(true),
        canGoNext = mutableStateOf(true),
        onPrevious = mutableStateOf({ previous++ }),
        onNext = mutableStateOf({ next++ }),
        layoutDirection = mutableStateOf(LayoutDirection.Ltr),
    )

    private fun scope(scale: Float = 1f, dispatcher: TestDispatcher = UnconfinedTestDispatcher()) =
        CoroutineScope(Job() + dispatcher + StoppedClock + Scale(scale))

    @Test
    fun elMesCambiaTrasLaSalida_noAlPedirlo() {
        val nav = navigation(scope())

        nav.previous()

        assertEquals(0, previous)
    }

    @Test
    fun unCambioDuranteOtroEjecutaAntesElPendiente() {
        val nav = navigation(scope())

        nav.previous()
        nav.next()

        assertEquals(1, previous)
        assertEquals(0, next)
    }

    @Test
    fun unCambioCanceladoSeEjecutaIgual_yUnaSolaVez_aunqueNoHayaLlegadoADespacharse() {
        // Con este despachador nada corre hasta avanzar: la pantalla se va antes del primer despacho. El despachador
        // sigue vivo tras cancelar (como el de la interfaz), así que lo pendiente de la cancelación sí corre.
        val dispatcher = StandardTestDispatcher()
        val scope = scope(dispatcher = dispatcher)
        val nav = navigation(scope)

        nav.previous()
        nav.previous()
        scope.cancel()
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(2, previous)
    }

    @Test
    fun sinAnimacionesDelSistemaElCambioEsInmediato() {
        val nav = navigation(scope(scale = 0f))

        nav.next()

        assertEquals(1, next)
    }
}
