package com.rocioplata.familyfinaiapp.ui.dashboard

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Un cambio de mes por gesto llega al ViewModel aunque la actividad se recree a mitad de la transición (CA-10). */
@RunWith(AndroidJUnit4::class)
class DashboardSwipeLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private var previous = 0

    private val state = DashboardUiState(
        month = YearMonth.of(2026, 10),
        canGoNext = true,
        isCurrentMonth = false,
        activeType = MovementType.EXPENSE,
        content = DashboardContentState.Loading,
    )

    private fun setContent() = rule.setContent {
        FamilyFinAIAppTheme(darkTheme = false) {
            DashboardContent(
                state = state,
                onPreviousMonth = { previous++ },
                onNextMonth = {},
                onCurrentMonth = {},
                onSelectType = {},
            )
        }
    }

    private fun swipeRight() = rule.onNodeWithTag("dashboard_content").performTouchInput {
        val y = 100.dp.toPx()
        swipe(Offset(width * 0.1f, y), Offset(width * 0.9f, y), 200)
    }

    @Test
    fun aSwipeInterruptedByRecreatingTheActivityStillChangesTheMonthOnce() {
        setContent()
        rule.mainClock.autoAdvance = false

        swipeRight()
        // La salida aún no termina: el mes todavía no cambió.
        assertEquals(0, previous)

        rule.activityRule.scenario.recreate()
        rule.mainClock.autoAdvance = true
        setContent()
        rule.waitForIdle()

        assertEquals(1, previous)
    }

    @Test
    fun aFinishedSwipeIsNotRepeatedAfterRecreating() {
        setContent()
        swipeRight()
        rule.waitForIdle()
        assertEquals(1, previous)

        rule.activityRule.scenario.recreate()
        setContent()
        rule.waitForIdle()

        assertEquals(1, previous)
    }
}
