package com.rocioplata.familyfinaiapp.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat

/**
 * La ventana del diálogo a pantalla completa no hereda de la actividad el color de los iconos de las barras del sistema:
 * sin esto, en el tema claro la hora y los iconos quedan claros sobre fondo claro y no se ven.
 */
@Composable
internal fun SystemBarIconsForTheme() {
    val view = LocalView.current
    val lightBackground = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = lightBackground
            isAppearanceLightNavigationBars = lightBackground
        }
    }
}
