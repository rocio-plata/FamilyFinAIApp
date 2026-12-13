package com.rocioplata.familyfinaiapp.ui.proposals

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.ui.movements.formatDate
import com.rocioplata.familyfinaiapp.ui.movements.formatted
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/** «Mover» de una propuesta de ordenar categorías (T-13 de la 019: RF-13, CA-07, CA-15). */
@RunWith(AndroidJUnit4::class)
class RecategorizeContentTest {
    @get:Rule
    val rule = createComposeRule()

    private fun category(id: String, name: String) = Category(id, CategoryType.EXPENSE, name, null, CategoryStatus.ACTIVE, emptyList())
    private val transport = category("c-transport", "Transporte")
    private val other = category("c-other", "Otros")
    private fun movement(id: String, day: Int, amount: Long) = Movement(
        id = id, type = MovementType.EXPENSE, amount = Money(amount, "CLP"), categoryId = "c-other", tagId = null,
        paymentMethodId = "p-1", title = "Uber", note = null, date = LocalDate.of(2026, 12, day), recordedBy = "u-1",
        createdAt = Instant.parse("2026-12-01T12:00:00Z"),
    )
    private val m1 = movement("m-1", 3, 5_200)
    private val m2 = movement("m-2", 7, 4_800)

    private fun state(rows: List<RecategorizeRow> = listOf(RecategorizeRow(m1, other), RecategorizeRow(m2, null))) =
        RecategorizeUiState(title = "Uber", target = transport, rows = rows)

    private val calls = mutableListOf<String>()

    private fun show(state: RecategorizeUiState, tagName: String? = null) = rule.setContent {
        FamilyFinAIAppTheme {
            RecategorizeContent(
                state,
                RecategorizeActions(
                    onBack = { calls += "back" },
                    onCheckedChange = { id, checked -> calls += "check:$id:$checked" },
                    onMove = { calls += "move" },
                ),
                targetTagName = tagName,
            )
        }
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    @Test
    fun filasConDiaMontoYCategoriaActual_casillasYAccion() {
        show(state())

        rule.onNodeWithText("Ordenar «Uber»").assertIsDisplayed()
        rule.onNodeWithText("no están en «Transporte», donde suelen ir", substring = true).assertIsDisplayed()
        // La casilla se lee con todo lo que identifica al movimiento.
        rule.onNodeWithTag("proposal_move_check_m-1").assertIsOn()
            .assertTextContains("${formatDate(m1.date)} · ${m1.amount.formatted()} · en «Otros»")
        rule.onNodeWithTag("proposal_move_check_m-2").assertTextContains("en «Categoría no disponible»", substring = true)
        rule.onNodeWithTag("proposal_recategorize_move").assertTextContains("Mover 2 movimientos").assertIsEnabled()

        rule.onNodeWithTag("proposal_move_check_m-1").performClick()
        rule.onNodeWithTag("proposal_recategorize_move").performClick()
        rule.onNodeWithTag("proposal_back").performClick()
        Espresso.pressBack()

        assertEquals(listOf("check:m-1:false", "move", "back", "back"), calls)
    }

    @Test
    fun conEtiqueta_laIntroduccionLaNombra() {
        show(state(), tagName = "App")

        rule.onNodeWithText("con la etiqueta «App»", substring = true).assertIsDisplayed()
    }

    @Test
    fun resultadosPorFila_yReintentar() {
        show(
            state(
                listOf(
                    RecategorizeRow(m1, other, result = MoveResult.Moved),
                    RecategorizeRow(m2, other, result = MoveResult.Failed(MovementFailure.Network)),
                ),
            ),
        )

        tag("proposal_move_status_m-1").assertTextContains("Movido")
        tag("proposal_move_status_m-2").assertTextContains("No se movió.", substring = true)
        // El resultado se anuncia (CA-15).
        tag("proposal_move_status_m-2").assert(
            SemanticsMatcher("liveRegion") { it.config.getOrNull(SemanticsProperties.LiveRegion) != null },
        )
        rule.onNodeWithTag("proposal_move_check_m-1").assertIsNotEnabled()
        rule.onNodeWithTag("proposal_move_check_m-2").assertIsEnabled()
        rule.onNodeWithTag("proposal_recategorize_move").assertTextContains("Reintentar 1 movimiento")
    }

    @Test
    fun destinoNoDisponible_oMoviendo_noSePuedeMover() {
        val shown = mutableStateOf(state().copy(targetAvailable = false))
        rule.setContent {
            FamilyFinAIAppTheme { RecategorizeContent(shown.value, RecategorizeActions()) }
        }
        tag("proposal_recategorize_target_unavailable").assertTextContains("«Transporte» ya no está activa", substring = true)
        rule.onNodeWithTag("proposal_recategorize_move").assertIsNotEnabled()

        shown.value = state().copy(isMoving = true)
        rule.onNodeWithTag("proposal_recategorize_move").assertIsNotEnabled()
        rule.onNodeWithTag("proposal_move_check_m-1").assertIsNotEnabled()
        tag("proposal_recategorize_target_unavailable").assertDoesNotExist()
    }

    @Test
    fun desmarcada_seMuestraSinMarcar() {
        show(state(listOf(RecategorizeRow(m1, other, checked = false), RecategorizeRow(m2, other))))

        rule.onNodeWithTag("proposal_move_check_m-1").assertIsOff()
        rule.onNodeWithTag("proposal_recategorize_move").assertTextContains("Mover 1 movimiento")
    }

    @Test
    fun aviso_seMuestraUnaVez_yQuedaConfirmado() {
        val shown = mutableStateOf(state().copy(notice = RecategorizeNotice.TargetUnavailable))
        rule.setContent {
            FamilyFinAIAppTheme {
                RecategorizeContent(shown.value, RecategorizeActions(onNoticeConsumed = { shown.value = shown.value.copy(notice = null) }))
            }
        }

        rule.onNodeWithText("«Transporte» ya no está activa: no se puede mover nada a ella.").assertIsDisplayed()
        assertEquals(null, shown.value.notice)
    }
}
