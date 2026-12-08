package com.rocioplata.familyfinaiapp.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val loaded = ProfileUiState(displayName = "Rocío Plata", email = EmailState.Loaded("rocio@example.com"))

    /** Hace de ViewModel: el estado vive fuera de la composición, como en la app. */
    private class Holder(initial: ProfileUiState) {
        var state by mutableStateOf(initial)
        var backs = 0
        var retries = 0
        var editName = 0
        var changePassword = 0
        var logouts = 0
        var confirmed = 0
        var dismissed = 0
        var consumed = 0
    }

    private fun show(state: ProfileUiState, fontScale: Float? = null): Holder {
        val holder = Holder(state)
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale ?: base.fontScale)) {
                FamilyFinAIAppTheme { Host(holder) }
            }
        }
        return holder
    }

    @Composable
    private fun Host(holder: Holder) {
        ProfileContent(
            state = holder.state,
            actions = ProfileActions(
                onBack = { holder.backs++ },
                onRetry = { holder.retries++ },
                onEditName = { holder.editName++ },
                onChangePassword = { holder.changePassword++ },
                onLogout = {
                    holder.logouts++
                    holder.state = holder.state.copy(confirmingLogout = true)
                },
                onConfirmLogout = {
                    holder.confirmed++
                    holder.state = holder.state.copy(confirmingLogout = false, operation = ProfileOperation.LoggingOut)
                },
                onDismissLogout = {
                    holder.dismissed++
                    holder.state = holder.state.copy(confirmingLogout = false)
                },
                onMessageConsumed = {
                    holder.consumed++
                    holder.state = holder.state.copy(message = null)
                },
            ),
        )
    }

    private val actionTags = listOf("profile_edit_name", "profile_change_password", "profile_logout")

    @Test
    fun muestraNombreCorreoYLasTresAcciones_yElCorreoNoSeEdita() {
        show(loaded)

        rule.onNodeWithText("Perfil").assertIsDisplayed()
        rule.onNodeWithTag("profile_name").assertTextEquals("Rocío Plata")
        rule.onNodeWithText("R").assertIsDisplayed()
        rule.onNodeWithText("Correo electrónico").assertIsDisplayed()
        rule.onNodeWithTag("profile_email").assertTextEquals("rocio@example.com")
        rule.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        listOf("Editar nombre", "Cambiar contraseña", "Cerrar sesión").forEach { rule.onNodeWithText(it).assertIsDisplayed() }
        actionTags.forEach {
            rule.onNodeWithTag(it, useUnmergedTree = true).assertIsEnabled()
        }
    }

    @Test
    fun lasAccionesSonBotones_yLlamanASuCallback() {
        val holder = show(loaded)

        rule.onNodeWithText("Editar nombre")
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        rule.onNodeWithText("Cambiar contraseña").performClick()

        assertEquals(1, holder.editName)
        assertEquals(1, holder.changePassword)
    }

    @Test
    fun mientrasCargaElCorreo_elNombreYaSeVe() {
        show(loaded.copy(email = EmailState.Loading))

        rule.onNodeWithTag("profile_name").assertTextEquals("Rocío Plata")
        rule.onNodeWithContentDescription("Cargando el correo…").assertIsDisplayed()
        rule.onAllNodesWithTag("profile_email").assertCountEquals(0)
    }

    @Test
    fun sinConexion_avisaDelCorreoYReintentar() {
        val holder = show(loaded.copy(email = EmailState.Unavailable(offline = true)))

        rule.onNodeWithTag("profile_name").assertTextEquals("Rocío Plata")
        rule.onNodeWithText("El correo no está disponible sin conexión.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").performClick()

        assertEquals(1, holder.retries)
    }

    @Test
    fun otroError_avisoDistinto() {
        show(loaded.copy(email = EmailState.Unavailable(offline = false)))

        rule.onNodeWithText("No se pudo cargar el correo.").assertIsDisplayed()
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
    }

    @Test
    fun sinNombre_avatarGenericoYSinNombre() {
        show(ProfileUiState(email = EmailState.Loaded("rocio@example.com")))

        rule.onAllNodesWithTag("profile_name").assertCountEquals(0)
        rule.onNodeWithTag("profile_email").assertIsDisplayed()
    }

    @Test
    fun cerrarSesion_pideConfirmacionConElAviso_yCancelarNoCierra() {
        val holder = show(loaded)

        rule.onNodeWithText("Cerrar sesión").performClick()
        rule.onNodeWithText("¿Cerrar sesión?").assertIsDisplayed()
        rule.onNodeWithText("Se cerrará tu sesión en todos tus dispositivos.").assertIsDisplayed()
        rule.onNodeWithTag("profile_logout_cancel").performClick()

        assertEquals(1, holder.dismissed)
        assertEquals(0, holder.confirmed)
        rule.onAllNodesWithTag("profile_logout_dialog").assertCountEquals(0)
    }

    @Test
    fun confirmarElCierre_muestraProgresoYDeshabilitaLasAcciones() {
        val holder = show(loaded)

        rule.onNodeWithText("Cerrar sesión").performClick()
        rule.onNodeWithTag("profile_logout_confirm").performClick()

        assertEquals(1, holder.confirmed)
        rule.onNodeWithContentDescription("Cerrando sesión…", useUnmergedTree = true).assertIsDisplayed()
        actionTags.forEach { rule.onNodeWithTag(it, useUnmergedTree = true).assertIsNotEnabled() }
        rule.onNodeWithText("Editar nombre").performClick()
        assertEquals(0, holder.editName)
    }

    @Test
    fun conOtraOperacionEnCurso_lasAccionesEstanDeshabilitadas() {
        show(loaded.copy(operation = ProfileOperation.SavingName))

        actionTags.forEach { rule.onNodeWithTag(it, useUnmergedTree = true).assertIsNotEnabled() }
        rule.onAllNodesWithTag("profile_logout_progress", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun losAvisosSeMuestranUnaVez() {
        val holder = show(loaded.copy(message = ProfileMessage.LogoutNeedsConnection))

        rule.onNodeWithText("Necesitas conexión para cerrar sesión.").assertIsDisplayed()
        // El aviso (`SnackbarDuration.Short`, 4 s) cuenta con el reloj virtual, que `waitUntil` solo avanza un fotograma
        // por consulta: en el emulador eso tarda más que la espera real, así que se avanza el reloj de una vez.
        rule.mainClock.advanceTimeBy(4_000)
        rule.waitUntil(timeoutMillis = 5_000) { holder.consumed == 1 }

        holder.state = holder.state.copy(message = ProfileMessage.PasswordChanged)
        rule.onNodeWithText("Contraseña actualizada.").assertIsDisplayed()
    }

    @Test
    fun laFlechaYElAtrasDelSistemaLlamanAlViewModel() {
        val holder = show(loaded)

        rule.onNodeWithTag("profile_back").performClick()
        pressBack()

        assertEquals(2, holder.backs)
    }

    @Test
    fun conFuenteGrandeYTextosLargos_lasAccionesSiguenAlAlcance() {
        val longName = "Rocío Alejandra de los Ángeles Plata Fernández del Campo"
        show(
            ProfileUiState(
                displayName = longName,
                email = EmailState.Loaded("una.direccion.de.correo.muy.larga.para.probar@example.com"),
            ),
            fontScale = 2f,
        )

        rule.onNodeWithTag("profile_name").assertTextEquals(longName)
        actionTags.forEach { rule.onNodeWithTag(it, useUnmergedTree = true).performScrollTo().assertIsDisplayed() }
        assertTrue(rule.onNodeWithText("Cerrar sesión").performScrollTo().fetchSemanticsNode().size.height > 0)
    }
}
