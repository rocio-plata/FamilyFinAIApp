package com.rocioplata.familyfinaiapp.ui.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme

// La separación que `NavigationBar` deja entre pestañas.
private val ITEM_SPACING = 8.dp
private const val MIN_LABEL_SP = 4f
private const val LABEL_STEP_SP = 0.5f

/**
 * Barra de pestañas. Los nombres crecen con la fuente del sistema solo hasta donde caben los cinco completos en una
 * línea, todos con el mismo tamaño: en un teléfono no hay sitio para cinco nombres al doble de tamaño.
 */
@Composable
fun MainBottomBar(
    selected: MainDestination,
    onSelect: (MainDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val labels = MainDestination.entries.map { stringResource(it.labelRes) }
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val insets = NavigationBarDefaults.windowInsets
        val spacing = with(density) { ITEM_SPACING.roundToPx() } * (labels.size - 1)
        val barWidth = constraints.maxWidth - insets.getLeft(density, direction) - insets.getRight(density, direction)
        val labelStyle = fittingLabelStyle(labels, itemWidth = (barWidth - spacing) / labels.size)
        NavigationBar {
            MainDestination.entries.forEachIndexed { index, destination ->
                NavigationBarItem(
                    selected = destination == selected,
                    onClick = { onSelect(destination) },
                    icon = { Icon(imageVector = destination.icon, contentDescription = null) },
                    label = { Text(text = labels[index], style = labelStyle, maxLines = 1, softWrap = false) },
                )
            }
        }
    }
}

/** El estilo de las etiquetas, reducido lo necesario para que la más larga quepa en [itemWidth] píxeles. */
@Composable
private fun fittingLabelStyle(labels: List<String>, itemWidth: Int): TextStyle {
    val base = MaterialTheme.typography.labelSmall
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    return remember(labels, itemWidth, base, density, measurer) {
        // Se mide en lugar de calcular: la escala de fuente de Android no es lineal.
        fun fits(style: TextStyle) = labels.all {
            measurer.measure(it, style, softWrap = false, maxLines = 1).size.width <= itemWidth
        }
        var size = base.fontSize.value
        var style = base
        while (size > MIN_LABEL_SP && !fits(style)) {
            size -= LABEL_STEP_SP
            // El espaciado entre letras se reduce a la par: sin eso, en pantallas estrechas no cabe.
            style = base.copy(
                fontSize = size.sp,
                letterSpacing = base.letterSpacing * (size / base.fontSize.value),
            )
        }
        style
    }
}

@Preview(showBackground = true)
@Composable
private fun MainBottomBarPreview() {
    FamilyFinAIAppTheme {
        MainBottomBar(selected = MainDestination.Home, onSelect = {})
    }
}

@Preview(showBackground = true, widthDp = 360, fontScale = 2f, name = "Fuente al máximo")
@Composable
private fun MainBottomBarLargeFontPreview() {
    FamilyFinAIAppTheme {
        MainBottomBar(selected = MainDestination.Budgets, onSelect = {})
    }
}
