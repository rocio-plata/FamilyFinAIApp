package com.rocioplata.familyfinaiapp.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.MotionDurationScale
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

// Cambio de mes deslizando y su transición (020), común a Inicio, Movimientos, Presupuestos y Reportes.

enum class MonthChangeDirection { Previous, Next }

/** Recorrido mínimo, en dp, de un gesto lento para cambiar de mes (RF-03). */
internal const val MONTH_SWIPE_DISTANCE_DP = 64f

/** Recorrido mínimo, en dp, de un gesto rápido. */
internal const val MONTH_SWIPE_FAST_DISTANCE_DP = 24f

/** Velocidad, en dp/s, a partir de la cual un gesto es rápido. */
internal const val MONTH_SWIPE_FAST_VELOCITY_DP = 1_000f

/**
 * Mes al que lleva un deslizamiento horizontal de [totalDx] px que termina a [velocityX] px/s, o nulo si no basta o
 * ese mes no está permitido (RF-01 a RF-03). Hacia la izquierda es el siguiente; en un idioma de derecha a izquierda
 * ([isRtl]), al revés, como las flechas. [density] son los px por dp.
 */
internal fun monthSwipeDirection(
    totalDx: Float,
    velocityX: Float,
    density: Float,
    isRtl: Boolean,
    canGoPrevious: Boolean,
    canGoNext: Boolean,
): MonthChangeDirection? {
    if (totalDx == 0f || density <= 0f) return null
    val distanceDp = abs(totalDx) / density
    val isFast = velocityX * totalDx > 0f && abs(velocityX) / density >= MONTH_SWIPE_FAST_VELOCITY_DP
    val isLongEnough = distanceDp >= MONTH_SWIPE_DISTANCE_DP ||
        (isFast && distanceDp >= MONTH_SWIPE_FAST_DISTANCE_DP)
    if (!isLongEnough) return null
    val towardLeft = totalDx < 0f
    val direction = if (towardLeft != isRtl) MonthChangeDirection.Next else MonthChangeDirection.Previous
    val allowed = when (direction) {
        MonthChangeDirection.Previous -> canGoPrevious
        MonthChangeDirection.Next -> canGoNext
    }
    return direction.takeIf { allowed }
}

private const val TRANSITION_SHIFT = 0.25f
private const val TRANSITION_OUT_MS = 100
private const val TRANSITION_IN_MS = 200

/**
 * Cambio de mes de una pestaña: decide el gesto y anima lo que va bajo el selector (RF-04, RF-06, RF-08). El mes sigue
 * en el ViewModel: cada cambio anima la salida, llama al callback real y anima la entrada del mes nuevo.
 */
class MonthNavigation internal constructor(
    private val scope: CoroutineScope,
    private val canGoPrevious: State<Boolean>,
    private val canGoNext: State<Boolean>,
    private val onPrevious: State<() -> Unit>,
    private val onNext: State<() -> Unit>,
    private val layoutDirection: State<LayoutDirection>,
) {
    internal val shift = Animatable(0f)
    internal val alpha = Animatable(1f)
    internal val isRtl: Boolean get() = layoutDirection.value == LayoutDirection.Rtl

    private var pending: PendingChange? = null
    private var job: Job? = null

    fun previous() = change(MonthChangeDirection.Previous) { onPrevious.value() }

    fun next() = change(MonthChangeDirection.Next) { onNext.value() }

    /**
     * Anima un cambio hacia [direction] y llama a [action] entre la salida y la entrada. Un cambio que llega durante
     * otro ejecuta antes el pendiente, y si la transición se cancela (la pantalla se va) el callback se llama igual: un
     * cambio pedido nunca se pierde.
     */
    fun change(direction: MonthChangeDirection, action: () -> Unit) {
        pending?.run()
        job?.cancel()
        // Con las animaciones del sistema desactivadas, sin salida: si no, se verían fotogramas en blanco (RF-04).
        if (scope.coroutineContext[MotionDurationScale]?.scaleFactor == 0f) {
            pending = null
            action()
            job = scope.launch {
                shift.snapTo(0f)
                alpha.snapTo(1f)
            }
            return
        }
        val change = PendingChange(action)
        pending = change
        // Hacia el mes siguiente el contenido sale hacia la izquierda (en LTR) y el nuevo entra por la derecha.
        val outSign = if ((direction == MonthChangeDirection.Next) != isRtl) -1f else 1f
        // Sin despachar: entra en el `try` ya, así que aunque la pantalla se vaya antes del primer fotograma, el `finally` corre.
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                coroutineScope {
                    launch { shift.animateTo(outSign * TRANSITION_SHIFT, tween(TRANSITION_OUT_MS, easing = FastOutLinearInEasing)) }
                    launch { alpha.animateTo(0f, tween(TRANSITION_OUT_MS, easing = FastOutLinearInEasing)) }
                }
                change.run()
                shift.snapTo(-outSign * TRANSITION_SHIFT)
                coroutineScope {
                    launch { shift.animateTo(0f, tween(TRANSITION_IN_MS, easing = LinearOutSlowInEasing)) }
                    launch { alpha.animateTo(1f, tween(TRANSITION_IN_MS, easing = LinearOutSlowInEasing)) }
                }
            } finally {
                change.run()
                if (pending === change) pending = null
            }
        }
    }

    internal fun onSwipeEnd(totalDx: Float, velocityX: Float, density: Float) {
        when (
            monthSwipeDirection(totalDx, velocityX, density, isRtl, canGoPrevious.value, canGoNext.value)
        ) {
            MonthChangeDirection.Previous -> previous()
            MonthChangeDirection.Next -> next()
            null -> Unit
        }
    }

    private class PendingChange(private val action: () -> Unit) {
        private var done = false

        fun run() {
            if (done) return
            done = true
            action()
        }
    }
}

@Composable
fun rememberMonthNavigation(
    canGoNext: Boolean,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    canGoPrevious: Boolean = true,
): MonthNavigation {
    val scope = rememberCoroutineScope()
    val previousAllowed = rememberUpdatedState(canGoPrevious)
    val nextAllowed = rememberUpdatedState(canGoNext)
    val previous = rememberUpdatedState(onPreviousMonth)
    val next = rememberUpdatedState(onNextMonth)
    val layoutDirection = rememberUpdatedState(LocalLayoutDirection.current)
    return remember(scope) { MonthNavigation(scope, previousAllowed, nextAllowed, previous, next, layoutDirection) }
}

/**
 * Detecta el deslizamiento horizontal sobre el contenido de la pestaña (RF-01 a RF-03). Solo empieza tras el umbral
 * táctil horizontal, así que un desplazamiento vertical lo toma antes la lista, y lo que ya se desplaza hacia los lados
 * (filtros, gráfico) consume el arrastre antes que este modificador (RF-05).
 */
fun Modifier.monthSwipe(navigation: MonthNavigation): Modifier = pointerInput(navigation) {
    val tracker = VelocityTracker()
    var totalDx = 0f
    detectHorizontalDragGestures(
        onDragStart = {
            tracker.resetTracking()
            totalDx = 0f
        },
        onDragEnd = { navigation.onSwipeEnd(totalDx, tracker.calculateVelocity().x, density) },
        onDragCancel = { totalDx = 0f },
    ) { change, dragAmount ->
        change.consume()
        totalDx += dragAmount
        tracker.addPosition(change.uptimeMillis, change.position)
    }
}

/** Desplaza y atenúa lo que va bajo el selector durante el cambio de mes (RF-04). */
fun Modifier.monthTransition(navigation: MonthNavigation): Modifier = graphicsLayer {
    translationX = navigation.shift.value * size.width
    alpha = navigation.alpha.value
}

/** Ítem de una lista con selector de mes que se mueve con el cambio de mes; lo que dibuja se apila en columna. */
fun LazyListScope.monthItem(
    navigation: MonthNavigation,
    key: Any? = null,
    content: @Composable LazyItemScope.() -> Unit,
) = item(key = key) {
    Column(Modifier.monthTransition(navigation)) { content() }
}

/** Ítems de una lista con selector de mes que se mueven con el cambio de mes. */
fun <T> LazyListScope.monthItems(
    navigation: MonthNavigation,
    items: List<T>,
    key: (T) -> Any,
    itemContent: @Composable LazyItemScope.(T) -> Unit,
) = items(count = items.size, key = { key(items[it]) }) { index ->
    Column(Modifier.monthTransition(navigation)) { itemContent(items[index]) }
}
