package com.rocioplata.familyfinaiapp.ui.main

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MainBottomBarTest {
    @get:Rule
    val rule = createComposeRule()

    private val labels = listOf("Inicio", "Movimientos", "Reportes", "Presupuestos", "Asistente")

    private fun show(width: Int, fontScale: Float) {
        rule.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, 600.dp))) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                    FamilyFinAIAppTheme {
                        MainBottomBar(selected = MainDestination.Home, onSelect = {}, modifier = Modifier.width(width.dp))
                    }
                }
            }
        }
    }

    private fun layoutOf(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(label, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun TextLayoutResult.constraints() = layoutInput.constraints.maxWidth

    private fun assertNoLabelIsCut() = labels.forEach {
        val layout = layoutOf(it)
        // No sirve `didOverflowWidth`: el layout de la semántica ocupa todo el ancho disponible y siempre lo marca.
        val needed = layout.multiParagraph.intrinsics.maxIntrinsicWidth
        assertTrue("«$it» se corta: pide $needed y tiene ${layout.constraints()}", needed <= layout.constraints())
        assertEquals(1, layout.lineCount)
    }

    @Test
    fun conLaFuenteAlMaximo_losCincoNombresSeVenCompletos() {
        show(width = 411, fontScale = 2f)

        assertNoLabelIsCut()
        assertEquals(1, labels.map { layoutOf(it).layoutInput.style.fontSize }.distinct().size)
    }

    @Test
    fun enUnaPantallaEstrechaConLaFuenteAlMaximo_tampocoSeCortan() {
        show(width = 320, fontScale = 2f)

        assertNoLabelIsCut()
    }

    @Test
    fun conLaFuenteNormal_noSeReducen() {
        show(width = 411, fontScale = 1f)

        assertNoLabelIsCut()
        labels.forEach { assertEquals(11f, layoutOf(it).layoutInput.style.fontSize.value) }
    }
}
