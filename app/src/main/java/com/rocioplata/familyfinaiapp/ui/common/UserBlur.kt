package com.rocioplata.familyfinaiapp.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.focus.FocusState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Para `Modifier.onFocusChanged`: llama a [onBlur] cuando el campo pierde el foco después de haberlo tenido, es decir,
 * cuando la persona sale de él. No lo llama si la pantalla se está cerrando o recreando (por ejemplo, al cambiar el modo
 * oscuro): al destruirse la actividad el campo también pierde el foco y, si no, un campo vacío quedaría marcado como
 * obligatorio sin que nadie lo haya tocado.
 */
@Composable
fun rememberUserBlurHandler(onBlur: () -> Unit): (FocusState) -> Unit {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnBlur by rememberUpdatedState(onBlur)
    return remember(lifecycle) {
        var hadFocus = false
        { focus ->
            if (focus.isFocused) {
                hadFocus = true
            } else if (hadFocus) {
                hadFocus = false
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) currentOnBlur()
            }
        }
    }
}
