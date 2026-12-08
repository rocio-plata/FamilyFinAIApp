package com.rocioplata.familyfinaiapp.ui.common

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.matcher.RootMatchers
import androidx.test.espresso.matcher.ViewMatchers.isRoot

/**
 * Cierra el teclado en la ventana de arriba: la del diálogo si hay uno abierto, si no la de la actividad.
 *
 * `Espresso.closeSoftKeyboard()` elige la raíz en el instante en que se llama: justo después de cerrar un diálogo encima de
 * otro o de recrear uno, el foco de ventana aún está pasando al diálogo que queda, así que elige la actividad, que no lo
 * recupera mientras ese diálogo siga abierto, y falla con `RootViewWithoutFocusException`.
 */
fun ComposeTestRule.closeSoftKeyboardOnTopWindow() {
    // Tras `scenario.recreate()` la actividad nueva puede no tener contenido Compose: entonces tampoco hay diálogo.
    val dialogOpen = onAllNodes(isDialog()).fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
    val root = onView(isRoot())
    (if (dialogOpen) root.inRoot(RootMatchers.isDialog()) else root).perform(closeSoftKeyboard())
}
