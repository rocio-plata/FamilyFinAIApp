package com.rocioplata.familyfinaiapp.ui.family

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.family.DeletionImpact
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Los dos pasos para eliminar una familia (CA-04 a CA-06 de la 022) y el diálogo del nombre (CA-01, CA-02). */
@RunWith(AndroidJUnit4::class)
class DeleteFamilyDialogTest {
    @get:Rule
    val rule = createComposeRule()

    private val impact = DeletionImpact(movements = 128, budgets = 1, categories = 14, paymentMethods = 4, members = 3, transfers = 1)
    private var deletion by mutableStateOf<FamilyDeletion>(FamilyDeletion.Risks(impact))
    private var closes = 0
    private var continues = 0
    private var confirms = 0
    private var retries = 0

    // El teclado abierto se queda para el siguiente test de la suite si no se cierra.
    @After
    fun closeKeyboard() = closeSoftKeyboard()

    private fun show(initial: FamilyDeletion, fontScale: Float = 1f) {
        deletion = initial
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                FamilyFinAIAppTheme {
                    DeleteFamilyDialog(
                        familyName = "Familia Plata",
                        deletion = deletion,
                        canConfirm = (deletion as? FamilyDeletion.Confirm)?.text == "Familia Plata",
                        actions = DeletionActions(
                            onRetryImpact = { retries++ },
                            onContinue = { continues++ },
                            onTextChange = { text -> deletion = (deletion as FamilyDeletion.Confirm).copy(text = text) },
                            onConfirm = { confirms++ },
                            onClose = { closes++ },
                        ),
                    )
                }
            }
        }
    }

    @Test
    fun losRiesgos_dicenQueNoSePuedeDeshacerYTodoLoQueSePierde() {
        show(FamilyDeletion.Risks(impact))

        listOf(
            "¿Eliminar «Familia Plata»?", "Esta acción no se puede deshacer.", "• 128 movimientos", "• 1 presupuesto",
            "• 14 categorías, con sus etiquetas", "• 4 medios de pago", "2 personas más perderán el acceso a la familia.",
            "Hay 1 transferencia con otra familia. Su parte se conserva allí como un movimiento normal.",
        ).forEach { rule.onNodeWithText(it).performScrollTo().assertIsDisplayed() }

        rule.onNodeWithTag("family_delete_continue").performScrollTo().performClick()
        assertEquals(1, continues)
        assertEquals(0, confirms)
    }

    @Test
    fun losRiesgos_deUnaFamiliaVaciaYSinMasPersonas_soloMuestranLoQueTiene() {
        show(FamilyDeletion.Risks(DeletionImpact(0, 0, 0, 0, members = 1, transfers = 0)))

        rule.onNodeWithText("La familia no tiene datos registrados.").assertIsDisplayed()
        rule.onNodeWithText("0 movimientos", substring = true).assertDoesNotExist()
        rule.onNodeWithTag("family_delete_members").assertDoesNotExist()
        rule.onNodeWithTag("family_delete_transfers").assertDoesNotExist()
    }

    @Test
    fun laConfirmacion_soloSeHabilitaConElNombre_yDiceElMotivoSiNo() {
        show(FamilyDeletion.Confirm(impact))
        val button = rule.onNodeWithTag("family_delete_confirm")
        button.performScrollTo().assertIsNotEnabled().assert(
            SemanticsMatcher.expectValue(
                SemanticsProperties.StateDescription,
                "Deshabilitado: el nombre escrito no coincide con el de la familia",
            ),
        )

        rule.onNodeWithTag("family_delete_field").performTextInput("Familia")
        button.assertIsNotEnabled()
        rule.onNodeWithTag("family_delete_field").performTextInput(" Plata")
        rule.onNodeWithTag("family_delete_field").performImeAction()
        assertEquals("«Listo» no elimina", 0, confirms)

        button.performScrollTo().assertIsEnabled().performClick()
        assertEquals(1, confirms)
    }

    @Test
    fun cancelarYAtras_enLosDosPasos_cierranSinEliminar() {
        show(FamilyDeletion.Risks(impact))
        rule.onNodeWithTag("family_delete_cancel").performScrollTo().performClick()
        rule.waitForIdle()
        pressBack()
        rule.waitForIdle()
        deletion = FamilyDeletion.Confirm(impact)
        rule.onNodeWithTag("family_delete_cancel").performScrollTo().performClick()
        rule.onNodeWithTag("family_delete_close").performClick()

        assertEquals(4, closes)
        assertEquals(0, confirms)
    }

    @Test
    fun mientrasSeElimina_noSePuedeCerrarNiRepetir() {
        show(FamilyDeletion.Confirm(impact, text = "Familia Plata", isDeleting = true))

        listOf("family_delete_close", "family_delete_cancel", "family_delete_confirm", "family_delete_field").forEach {
            rule.onNodeWithTag(it).assertIsNotEnabled()
        }
        rule.onNodeWithText("Eliminando la familia…").assertIsDisplayed()
    }

    @Test
    fun sinLasCantidades_ofreceReintentar() {
        show(FamilyDeletion.ImpactError(FamilyAccessFailure.Offline))

        rule.onNodeWithTag("family_delete_impact_error").assertTextEquals("Necesitas conexión para eliminar la familia.")
        rule.onNodeWithTag("family_delete_continue").assertDoesNotExist()
        rule.onNodeWithTag("family_delete_retry").performClick()
        assertEquals(1, retries)
    }

    @Test
    fun losErroresSeVenConLoEscrito() {
        show(FamilyDeletion.Confirm(impact, text = "Familia Plata", error = DeletionError.Unknown))
        rule.onNodeWithTag("family_delete_error").assertIsDisplayed()

        deletion = FamilyDeletion.Risks(impact, nameChanged = true)
        rule.onNodeWithTag("family_delete_name_changed").assertIsDisplayed()
    }

    @Test
    fun conFuenteGrandeYTeclado_seLlegaATodasLasAcciones() {
        show(FamilyDeletion.Risks(impact), fontScale = 2f)
        rule.onNodeWithTag("family_delete_continue").performScrollTo().assertIsDisplayed()

        deletion = FamilyDeletion.Confirm(impact)
        rule.onNodeWithTag("family_delete_field").performScrollTo().performClick()
        rule.onNodeWithTag("family_delete_confirm").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("family_delete_cancel").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun elNombre_muestraElContadorElErrorYElDescarte() {
        var form by mutableStateOf(FamilyNameFormState("Depto", "Familia Plata", error = FamilyCreateError.Duplicate))
        var submits = 0
        var discards = 0
        rule.setContent {
            FamilyFinAIAppTheme {
                FamilyNameDialog(
                    form,
                    NameActions(
                        onChange = { form = form.copy(text = it, error = null) },
                        onSubmit = { submits++ },
                        onConfirmDiscard = { discards++ },
                    ),
                )
            }
        }
        rule.onNodeWithTag("family_name_counter", useUnmergedTree = true).assertTextEquals("5 / 60")
        rule.onNodeWithTag("family_name_error", useUnmergedTree = true).assertTextEquals("Ya perteneces a una familia con ese nombre")
        rule.onNodeWithTag("family_name_save").performClick()
        assertEquals(1, submits)

        form = form.copy(confirmingDiscard = true)
        rule.onNodeWithTag("family_name_discard_confirm").performClick()
        assertEquals(1, discards)
    }
}
