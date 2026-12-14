package com.rocioplata.familyfinaiapp.ui.common

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.runtime.CompositionLocalProvider
import android.content.res.Configuration
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.time.temporal.WeekFields
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** En Android (no en la JVM de los tests unitarios) es donde importa que `WeekFields` respete la extensión `fw`. */
class MondayFirstCalendarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun weekStartsOnMondayKeepingTheLanguage() {
        listOf(Locale.US, Locale.forLanguageTag("es-US"), Locale.forLanguageTag("es-CL"), Locale.forLanguageTag("pt-BR"))
            .forEach { base ->
                val locale = mondayFirstLocale(base)
                assertEquals("$base", DayOfWeek.MONDAY, WeekFields.of(locale).firstDayOfWeek)
                assertEquals(base.language, locale.language)
                assertEquals(base.country, locale.country)
            }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun datePickerShowsMondayAsTheFirstColumn() {
        composeTestRule.setContent {
            val configuration = Configuration(LocalConfiguration.current).apply { setLocale(Locale.US) }
            CompositionLocalProvider(LocalConfiguration provides configuration) {
                val state = rememberMondayFirstDatePickerState(
                    initialSelectedDateMillis = 1_796_947_200_000, // 2026-12-10 UTC
                    selectableDates = DatePickerDefaults.AllDates,
                )
                DatePicker(state = state)
            }
        }
        // La cabecera lee cada columna con el nombre completo del día; la de más a la izquierda es la del lunes.
        val weekdays = DayOfWeek.entries.map { it.getDisplayName(TextStyle.FULL, Locale.US) }.toSet()
        val headers = composeTestRule.onAllNodes(
            SemanticsMatcher("weekday header") { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.singleOrNull() in weekdays
            },
        ).fetchSemanticsNodes()
        assertEquals(7, headers.size)
        val first = headers.minBy { it.boundsInRoot.left }
        assertEquals(listOf("Monday"), first.config[SemanticsProperties.ContentDescription])
    }
}
