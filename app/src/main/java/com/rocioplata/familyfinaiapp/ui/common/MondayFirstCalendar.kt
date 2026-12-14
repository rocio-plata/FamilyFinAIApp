package com.rocioplata.familyfinaiapp.ui.common

import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import java.util.Locale

/**
 * Locale de los calendarios de la app: el de [base] con la semana empezando el lunes (extensión Unicode `fw`), sin
 * cambiar el idioma ni el formato de las fechas.
 */
fun mondayFirstLocale(base: Locale): Locale =
    Locale.Builder().setLocale(base).setUnicodeLocaleKeyword("fw", "mon").build()

/**
 * Como `rememberDatePickerState`, pero con la semana empezando el lunes: todo calendario de la app debe crear su
 * estado con esta función. Conserva la fecha elegida, el mes mostrado y el modo al recrear la pantalla; [selectableDates]
 * se fija al crearlo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberMondayFirstDatePickerState(
    initialSelectedDateMillis: Long? = null,
    selectableDates: SelectableDates,
): DatePickerState {
    val locale = mondayFirstLocale(LocalConfiguration.current.locales[0])
    val saver = Saver<DatePickerState, List<Any?>>(
        save = { listOf(it.selectedDateMillis, it.displayedMonthMillis, it.displayMode == DisplayMode.Input) },
        restore = { saved ->
            DatePickerState(
                locale = locale,
                initialSelectedDateMillis = saved[0] as Long?,
                initialDisplayedMonthMillis = saved[1] as Long?,
                initialDisplayMode = if (saved[2] as Boolean) DisplayMode.Input else DisplayMode.Picker,
                selectableDates = selectableDates,
            )
        },
    )
    return rememberSaveable(locale, saver = saver) {
        DatePickerState(
            locale = locale,
            initialSelectedDateMillis = initialSelectedDateMillis,
            selectableDates = selectableDates,
        )
    }
}
