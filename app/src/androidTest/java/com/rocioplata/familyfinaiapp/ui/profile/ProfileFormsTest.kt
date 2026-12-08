package com.rocioplata.familyfinaiapp.ui.profile

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.header.HeaderData
import com.rocioplata.familyfinaiapp.domain.header.HeaderRefreshResult
import com.rocioplata.familyfinaiapp.domain.header.HeaderRepository
import com.rocioplata.familyfinaiapp.domain.header.Timed
import com.rocioplata.familyfinaiapp.domain.profile.ProfileFailure
import com.rocioplata.familyfinaiapp.domain.profile.ProfileRepository
import com.rocioplata.familyfinaiapp.domain.profile.ProfileResult
import com.rocioplata.familyfinaiapp.domain.profile.UserProfile
import com.rocioplata.familyfinaiapp.session.LogoutResult
import com.rocioplata.familyfinaiapp.ui.common.closeSoftKeyboardOnTopWindow
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Formularios de «Perfil» (T-10) con el ViewModel real y repositorios falsos, sin red ni caché. */
@RunWith(AndroidJUnit4::class)
class ProfileFormsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private class FakeHeader : HeaderRepository {
        val data = MutableStateFlow(HeaderData(displayName = Timed("Rocío", 1L)))
        override val header = data
        override suspend fun refresh() = HeaderRefreshResult()
        override suspend fun clear() = Unit
        override suspend fun addFamily(family: Family) = Unit
        override suspend fun removeFamily(familyId: String) = Unit
        override suspend fun setFamilyOrder(orderedIds: List<String>) = Unit
        override suspend fun updateFamily(familyId: String, change: (Family) -> Family) = Unit
        override suspend fun setUnreadNotifications(count: Int) = Unit
        override suspend fun setDisplayName(name: String) {
            data.value = data.value.copy(displayName = Timed(name, 1L))
        }
    }

    private class FakeProfile(private val header: FakeHeader) : ProfileRepository {
        var nameResult: ProfileResult<String>? = null
        var passwordResult: ProfileResult<Unit> = ProfileResult.Success(Unit)
        val names = mutableListOf<String>()
        var passwordCalls = 0

        override suspend fun load() = ProfileResult.Success(UserProfile("rocio@example.com", "Rocío"))

        override suspend fun updateDisplayName(name: String): ProfileResult<String> {
            names += name
            val result = nameResult ?: ProfileResult.Success(name)
            if (result is ProfileResult.Success) header.setDisplayName(result.value)
            return result
        }

        override suspend fun changePassword(currentPassword: String, newPassword: String): ProfileResult<Unit> {
            passwordCalls++
            return passwordResult
        }
    }

    private val header = FakeHeader()
    private val profile = FakeProfile(header)
    private lateinit var viewModel: ProfileViewModel

    // El ViewModel vive fuera de la composición, como en la app: sobrevive a recrear la pantalla.
    private fun show(restoration: StateRestorationTester? = null) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            viewModel = ProfileViewModel(profile, header, logout = { LogoutResult.Success }, onClose = {})
        }
        val content = @androidx.compose.runtime.Composable {
            FamilyFinAIAppTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                ProfileContent(state = state, actions = viewModel.toActions())
            }
        }
        if (restoration != null) restoration.setContent(content) else rule.setContent(content)
        rule.onNodeWithTag("profile_email").assertIsDisplayed()
    }

    @After
    fun tearDown() {
        // Si no, el siguiente test puede encontrar el teclado abierto y `pressBack` no llega a su diálogo. En la ventana de
        // arriba: tras recrear la pantalla el diálogo abierto es una ventana nueva que aún no tiene el foco.
        rule.closeSoftKeyboardOnTopWindow()
    }

    private fun nameField() = rule.onNodeWithTag("profile_name_field")
    private fun passwordField(field: PasswordField) = rule.onNodeWithTag("profile_password_${field.name}")

    // --- Editar nombre ---

    @Test
    fun editarNombre_abreConElActualYContador() {
        show()

        rule.onNodeWithText("Editar nombre").performClick()

        rule.onNodeWithTag("profile_name_dialog").assertIsDisplayed()
        nameField().assertTextContains("Rocío")
        rule.onNodeWithText("5 / 60").assertIsDisplayed()
    }

    @Test
    fun nombreVacio_muestraElErrorYNoGuarda_yElTopeEs60() {
        show()
        rule.onNodeWithText("Editar nombre").performClick()

        nameField().performTextClearance()
        rule.onNodeWithTag("profile_name_save").performClick()
        rule.onNodeWithText("Este campo es obligatorio.").assertIsDisplayed()
        nameField().assertIsFocused()
        assertEquals(0, profile.names.size)

        nameField().performTextInput("a".repeat(61))
        rule.onNodeWithText("60 / 60").assertIsDisplayed()
    }

    @Test
    fun guardarUnNombreValido_cierraYSeVeEnPerfil() {
        show()
        rule.onNodeWithText("Editar nombre").performClick()

        nameField().performTextClearance()
        nameField().performTextInput("Rocío Plata")
        rule.onNodeWithTag("profile_name_save").performClick()

        rule.onAllNodesWithTag("profile_name_dialog").assertCountEquals(0)
        rule.onNodeWithTag("profile_name").assertTextContains("Rocío Plata")
        assertEquals(listOf("Rocío Plata"), profile.names)
    }

    @Test
    fun nombreSinConexion_avisaEnElFormularioYConservaLoEscrito() {
        profile.nameResult = ProfileResult.Failure(ProfileFailure.Offline)
        show()
        rule.onNodeWithText("Editar nombre").performClick()
        nameField().performTextClearance()
        nameField().performTextInput("Rocío Plata")

        rule.onNodeWithTag("profile_name_save").performClick()

        rule.onNodeWithText("Sin conexión. Revisa tu red e inténtalo de nuevo.").assertIsDisplayed()
        nameField().assertTextContains("Rocío Plata")
    }

    @Test
    fun atrasConCambios_pideDescarte_seguirEditandoConserva_yDescartarCierra() {
        show()
        rule.onNodeWithText("Editar nombre").performClick()
        nameField().performTextInput(" P")
        closeSoftKeyboard()

        pressBack()
        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithTag("profile_discard_keep").performClick()
        nameField().assertTextContains("Rocío P")

        rule.onNodeWithTag("profile_name_cancel").performClick()
        rule.onNodeWithTag("profile_discard_confirm").performClick()
        rule.onAllNodesWithTag("profile_name_dialog").assertCountEquals(0)
        rule.onNodeWithTag("profile_name").assertTextContains("Rocío")
    }

    @Test
    fun cancelarSinCambios_cierraSinPreguntar() {
        show()
        rule.onNodeWithText("Editar nombre").performClick()

        rule.onNodeWithTag("profile_name_cancel").performClick()

        rule.onAllNodesWithTag("profile_name_dialog").assertCountEquals(0)
        rule.onAllNodesWithText("¿Descartar los cambios?").assertCountEquals(0)
    }

    @Test
    fun alRecrearLaPantalla_elFormularioYLoEscritoSeConservan() {
        val restoration = StateRestorationTester(rule)
        show(restoration)
        rule.onNodeWithText("Editar nombre").performClick()
        nameField().performTextInput(" P")

        restoration.emulateSavedInstanceStateRestore()

        nameField().assertTextContains("Rocío P")
    }

    // --- Cambiar contraseña ---

    @Test
    fun cambiarContrasena_abreTresCamposOcultos_yMostrarCambiaSuEtiqueta() {
        show()
        rule.onNodeWithText("Cambiar contraseña").performClick()

        rule.onNodeWithTag("profile_password_dialog").assertIsDisplayed()
        listOf("Contraseña actual", "Nueva contraseña", "Repetir nueva contraseña").forEach {
            rule.onNodeWithText(it).assertIsDisplayed()
        }
        rule.onAllNodesWithContentDescription("Mostrar contraseña").assertCountEquals(3)

        rule.onAllNodesWithContentDescription("Mostrar contraseña")[1].performClick()

        rule.onAllNodesWithContentDescription("Mostrar contraseña").assertCountEquals(2)
        rule.onNodeWithContentDescription("Ocultar contraseña").assertIsDisplayed()
    }

    // Al destruirse la actividad el campo pierde el foco sin que la persona haya salido de él: no es «tocado».
    @Test
    fun alRecrearLaActividad_elCampoVacioConFocoNoSeMarcaComoObligatorio() {
        show()
        rule.onNodeWithText("Cambiar contraseña").performClick()
        passwordField(PasswordField.Current).performClick().assertIsFocused()

        rule.activityRule.scenario.recreate()

        val form = viewModel.uiState.value.form as ProfileForm.ChangePassword
        PasswordField.entries.forEach { assertNull(form.field(it).error) }
    }

    @Test
    fun guardarVacio_marcaLosTresYLlevaElFocoALaActual() {
        show()
        rule.onNodeWithText("Cambiar contraseña").performClick()

        rule.onNodeWithTag("profile_password_save").performClick()

        rule.onAllNodesWithText("Este campo es obligatorio.").assertCountEquals(3)
        passwordField(PasswordField.Current).assertIsFocused()
        assertEquals(0, profile.passwordCalls)
    }

    @Test
    fun nuevaCortaYRepeticionDistinta_marcanSusCampos() {
        show()
        rule.onNodeWithText("Cambiar contraseña").performClick()
        passwordField(PasswordField.Current).performTextInput("actual")
        passwordField(PasswordField.New).performTextInput("corta")
        passwordField(PasswordField.Confirmation).performTextInput("otra")

        rule.onNodeWithTag("profile_password_save").performClick()

        rule.onNodeWithText("La contraseña debe tener al menos 8 caracteres.").assertIsDisplayed()
        rule.onNodeWithText("Las contraseñas no coinciden.").assertIsDisplayed()
        passwordField(PasswordField.New).assertIsFocused()
        assertEquals(0, profile.passwordCalls)
    }

    @Test
    fun contrasenaActualIncorrecta_seMuestraEnSuCampo() {
        profile.passwordResult = ProfileResult.Failure(ProfileFailure.WrongCurrentPassword)
        show()
        rule.onNodeWithText("Cambiar contraseña").performClick()
        passwordField(PasswordField.Current).performTextInput("mala")
        passwordField(PasswordField.New).performTextInput("nueva-123")
        passwordField(PasswordField.Confirmation).performTextInput("nueva-123")

        rule.onNodeWithTag("profile_password_save").performClick()

        rule.onNodeWithText("La contraseña actual no es correcta.").assertIsDisplayed()
        rule.onNodeWithTag("profile_password_dialog").assertIsDisplayed()
    }

    @Test
    fun contrasenaCambiada_cierraYAvisa() {
        show()
        rule.onNodeWithText("Cambiar contraseña").performClick()
        passwordField(PasswordField.Current).performTextInput("actual-123")
        passwordField(PasswordField.New).performTextInput("nueva-123")
        passwordField(PasswordField.Confirmation).performTextInput("nueva-123")

        rule.onNodeWithTag("profile_password_save").performClick()

        rule.onAllNodesWithTag("profile_password_dialog").assertCountEquals(0)
        rule.onNodeWithText("Contraseña actualizada.").assertIsDisplayed()
        assertEquals(1, profile.passwordCalls)
    }

    @Test
    fun cerrarLaContrasenaConCambios_pideDescarte() {
        show()
        rule.onNodeWithText("Cambiar contraseña").performClick()
        passwordField(PasswordField.Current).performTextInput("a")

        rule.onNodeWithTag("profile_password_close").performClick()

        rule.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()
        rule.onNodeWithTag("profile_discard_confirm").performClick()
        rule.onAllNodesWithTag("profile_password_dialog").assertCountEquals(0)
    }
}
