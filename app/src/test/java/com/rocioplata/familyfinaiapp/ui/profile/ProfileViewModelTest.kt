package com.rocioplata.familyfinaiapp.ui.profile

import com.rocioplata.familyfinaiapp.data.family.FakeHeaderRepository
import com.rocioplata.familyfinaiapp.domain.auth.FieldError
import com.rocioplata.familyfinaiapp.domain.header.Timed
import com.rocioplata.familyfinaiapp.domain.profile.ProfileFailure
import com.rocioplata.familyfinaiapp.domain.profile.ProfileRepository
import com.rocioplata.familyfinaiapp.domain.profile.ProfileResult
import com.rocioplata.familyfinaiapp.domain.profile.UserProfile
import com.rocioplata.familyfinaiapp.session.LogoutResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ProfileViewModelTest {
    @Before
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Responde con lo configurado; con una puerta, espera a que se abra. Renombrar con éxito fija el nombre en la cabecera. */
    private class FakeProfile(private val header: FakeHeaderRepository) : ProfileRepository {
        var loadResult: ProfileResult<UserProfile> = ProfileResult.Success(UserProfile("rocio@example.com", "Rocío"))
        var loadGate: CompletableDeferred<Unit>? = null
        var nameResult: ProfileResult<String>? = null
        var nameGate: CompletableDeferred<Unit>? = null
        var passwordResult: ProfileResult<Unit> = ProfileResult.Success(Unit)
        var passwordGate: CompletableDeferred<Unit>? = null
        var loads = 0
        val names = mutableListOf<String>()
        val passwords = mutableListOf<Pair<String, String>>()

        override suspend fun load(): ProfileResult<UserProfile> {
            loads++
            loadGate?.await()
            return loadResult
        }

        override suspend fun updateDisplayName(name: String): ProfileResult<String> {
            names += name
            nameGate?.await()
            val result = nameResult ?: ProfileResult.Success(name)
            if (result is ProfileResult.Success) header.setDisplayName(result.value)
            return result
        }

        override suspend fun changePassword(currentPassword: String, newPassword: String): ProfileResult<Unit> {
            passwords += currentPassword to newPassword
            passwordGate?.await()
            return passwordResult
        }
    }

    private val header = FakeHeaderRepository().apply { data.value = data.value.copy(displayName = Timed("Rocío", 1L)) }
    private val repo = FakeProfile(header)
    private var closes = 0
    private var logouts = 0
    private var logoutResult = LogoutResult.Success
    private var logoutGate: CompletableDeferred<Unit>? = null
    private var logoutError: Exception? = null

    private fun TestScope.create(): ProfileViewModel {
        val vm = ProfileViewModel(
            repo,
            header,
            logout = {
                logouts++
                logoutGate?.await()
                logoutError?.let { throw it }
                logoutResult
            },
            onClose = { closes++ },
        )
        advanceUntilIdle()
        return vm
    }

    private fun ProfileViewModel.state() = uiState.value
    private fun ProfileViewModel.nameForm() = state().form as ProfileForm.EditName
    private fun ProfileViewModel.passwordForm() = state().form as ProfileForm.ChangePassword
    private fun ProfileViewModel.passwordError(field: PasswordField) = passwordForm().field(field).error

    private fun ProfileViewModel.fillPassword(current: String = "actual-123", new: String = "nueva-123", confirmation: String = new) {
        onPasswordChange(PasswordField.Current, current)
        onPasswordChange(PasswordField.New, new)
        onPasswordChange(PasswordField.Confirmation, confirmation)
    }

    // --- Carga (RF-02, RF-03) ---

    @Test
    fun alAbrir_muestraElNombreDeLaCabeceraYElCorreoDelBackend() = runTest {
        val vm = create()

        assertEquals("Rocío", vm.state().displayName)
        assertEquals(EmailState.Loaded("rocio@example.com"), vm.state().email)
        assertEquals(1, repo.loads)
    }

    @Test
    fun mientrasCarga_elNombreYaSeVeYElCorreoEstaCargando() = runTest {
        repo.loadGate = CompletableDeferred()
        val vm = create()

        assertEquals("Rocío", vm.state().displayName)
        assertEquals(EmailState.Loading, vm.state().email)
    }

    @Test
    fun sinConexion_elCorreoNoEstaDisponible_yAlReintentarConRedAparece() = runTest {
        repo.loadResult = ProfileResult.Failure(ProfileFailure.Offline)
        val vm = create()
        assertEquals(EmailState.Unavailable(offline = true), vm.state().email)
        assertEquals("Rocío", vm.state().displayName)

        repo.loadResult = ProfileResult.Success(UserProfile("rocio@example.com", "Rocío"))
        vm.reload()
        advanceUntilIdle()

        assertEquals(EmailState.Loaded("rocio@example.com"), vm.state().email)
    }

    @Test
    fun errorDeRed_cuentaComoSinConexion_yOtroErrorNo() = runTest {
        repo.loadResult = ProfileResult.Failure(ProfileFailure.Network)
        assertEquals(EmailState.Unavailable(offline = true), create().state().email)

        repo.loadResult = ProfileResult.Failure(ProfileFailure.Unknown)
        assertEquals(EmailState.Unavailable(offline = false), create().state().email)
    }

    @Test
    fun reintentar_pasaPorCargando() = runTest {
        repo.loadResult = ProfileResult.Failure(ProfileFailure.Offline)
        val vm = create()
        repo.loadGate = CompletableDeferred()

        vm.reload()
        advanceUntilIdle()

        assertEquals(EmailState.Loading, vm.state().email)
    }

    @Test
    fun unaRecargaConFallo_noBorraElCorreoYaMostrado() = runTest {
        val vm = create()
        repo.loadResult = ProfileResult.Failure(ProfileFailure.Offline)

        vm.reload()
        advanceUntilIdle()

        assertEquals(EmailState.Loaded("rocio@example.com"), vm.state().email)
    }

    @Test
    fun recargarConUnaConsultaEnCurso_noLanzaOtra() = runTest {
        repo.loadGate = CompletableDeferred()
        val vm = create()

        vm.reload()
        vm.reload()
        advanceUntilIdle()

        assertEquals(1, repo.loads)
    }

    @Test
    fun elNombreSigueALaCabecera() = runTest {
        val vm = create()

        header.setDisplayName("Otro")
        advanceUntilIdle()

        assertEquals("Otro", vm.state().displayName)
    }

    @Test
    fun sinNombreEnLaCabecera_elNombreEsNulo() = runTest {
        header.data.value = header.data.value.copy(displayName = null)

        assertNull(create().state().displayName)
    }

    // --- Editar nombre (RF-04) ---

    @Test
    fun editarNombre_abreConElNombreActual() = runTest {
        val vm = create()

        vm.openEditName()

        assertEquals(ProfileForm.EditName(initial = "Rocío", name = ProfileFieldState("Rocío")), vm.state().form)
    }

    @Test
    fun guardarUnNombreValido_loEnviaRecortado_cierraYSeVeElNuevo() = runTest {
        val vm = create()
        vm.openEditName()
        vm.onNameChange("  Rocío Plata  ")

        vm.saveName()
        advanceUntilIdle()

        assertEquals(listOf("Rocío Plata"), repo.names)
        assertNull(vm.state().form)
        assertNull(vm.state().operation)
        assertEquals("Rocío Plata", vm.state().displayName)
    }

    @Test
    fun guardarElMismoNombre_conOSinEspacios_cierraSinLlamar() = runTest {
        val vm = create()
        for (text in listOf("Rocío", "  Rocío ")) {
            vm.openEditName()
            vm.onNameChange(text)

            vm.saveName()
            advanceUntilIdle()

            assertNull(text, vm.state().form)
        }
        assertTrue(repo.names.isEmpty())
    }

    @Test
    fun nombreVacioOSoloEspacios_esObligatorioYNoSeEnvia() = runTest {
        val vm = create()
        vm.openEditName()
        for (text in listOf("", "   ")) {
            vm.onNameChange(text)

            vm.saveName()
            advanceUntilIdle()

            assertEquals(text, ProfileFieldError.Invalid(FieldError.REQUIRED), vm.nameForm().name.error)
        }
        assertEquals(2, vm.nameForm().invalidSubmitCount)
        assertTrue(repo.names.isEmpty())
    }

    @Test
    fun noSePuedenEscribirMasDe60Caracteres() = runTest {
        val vm = create()
        vm.openEditName()

        vm.onNameChange("a".repeat(61))

        assertEquals("a".repeat(60), vm.nameForm().name.value)
    }

    @Test
    fun elErrorApareceAlPerderElFoco_ySigueALoQueSeEscribe() = runTest {
        val vm = create()
        vm.openEditName()
        vm.onNameChange("")
        assertNull(vm.nameForm().name.error)

        vm.onNameBlur()
        assertEquals(ProfileFieldError.Invalid(FieldError.REQUIRED), vm.nameForm().name.error)

        vm.onNameChange("R")
        assertNull(vm.nameForm().name.error)
    }

    @Test
    fun sinConexion_avisaEnElFormulario_yConservaLoEscrito() = runTest {
        repo.nameResult = ProfileResult.Failure(ProfileFailure.Offline)
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío Plata")

        vm.saveName()
        advanceUntilIdle()

        assertEquals(ProfileFormError.NoConnection, vm.nameForm().error)
        assertEquals("Rocío Plata", vm.nameForm().name.value)
        assertEquals("Rocío", vm.state().displayName)
        assertNull(vm.state().operation)
    }

    @Test
    fun otroError_esGenerico_yAlEscribirDesaparece() = runTest {
        repo.nameResult = ProfileResult.Failure(ProfileFailure.Unknown)
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío Plata")

        vm.saveName()
        advanceUntilIdle()
        assertEquals(ProfileFormError.Generic, vm.nameForm().error)

        vm.onNameChange("Rocío Plata S")
        assertNull(vm.nameForm().error)
    }

    @Test
    fun nombreRechazadoPorElBackend_seMarcaEnElCampo() = runTest {
        repo.nameResult = ProfileResult.Failure(ProfileFailure.InvalidDisplayName)
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío Plata")

        vm.saveName()
        advanceUntilIdle()

        assertEquals(ProfileFieldError.NameRejected, vm.nameForm().name.error)
        assertNull(vm.nameForm().error)
    }

    @Test
    fun guardarDosVeces_enviaUnaSola_yDuranteElGuardadoNoSeEdita() = runTest {
        repo.nameGate = CompletableDeferred()
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío Plata")

        vm.saveName()
        vm.saveName()
        advanceUntilIdle()
        assertEquals(ProfileOperation.SavingName, vm.state().operation)
        vm.onNameChange("otra cosa")
        vm.requestCloseForm()
        vm.back()

        assertEquals("Rocío Plata", vm.nameForm().name.value)
        assertFalse(vm.state().confirmingDiscard)
        assertEquals(0, closes)
        repo.nameGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("Rocío Plata"), repo.names)
        assertNull(vm.state().form)
    }

    @Test
    fun conUnFormularioAbierto_noSeAbreOtro() = runTest {
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío P")

        vm.openEditName()

        assertEquals("Rocío P", vm.nameForm().name.value)
    }

    // --- Descarte y atrás (CA-15) ---

    @Test
    fun cerrarSinCambios_cierraDirectamente() = runTest {
        val vm = create()
        vm.openEditName()

        vm.requestCloseForm()

        assertNull(vm.state().form)
        assertFalse(vm.state().confirmingDiscard)
    }

    @Test
    fun cerrarConCambios_pideConfirmar_yDescartarCierra() = runTest {
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío P")

        vm.requestCloseForm()
        assertTrue(vm.state().confirmingDiscard)
        assertEquals("Rocío P", vm.nameForm().name.value)

        vm.confirmDiscard()
        assertNull(vm.state().form)
        assertFalse(vm.state().confirmingDiscard)
    }

    @Test
    fun seguirEditando_conservaLoEscrito() = runTest {
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío P")
        vm.requestCloseForm()

        vm.dismissDiscard()

        assertFalse(vm.state().confirmingDiscard)
        assertEquals("Rocío P", vm.nameForm().name.value)
    }

    @Test
    fun atras_cierraDeUnoEnUno_yAlFinalCierraPerfil() = runTest {
        val vm = create()
        vm.openEditName()
        vm.onNameChange("Rocío P")

        vm.back()
        assertTrue(vm.state().confirmingDiscard)
        vm.back()
        assertFalse(vm.state().confirmingDiscard)
        assertEquals("Rocío P", vm.nameForm().name.value)
        vm.onNameChange("Rocío")
        vm.back()
        assertNull(vm.state().form)
        assertEquals(0, closes)

        vm.back()
        assertEquals(1, closes)
    }

    // --- Cambiar contraseña (RF-05, RF-06; T-08) ---

    @Test
    fun cambiarContrasena_abreVacioYConTodoOculto() = runTest {
        val vm = create()

        vm.openChangePassword()

        assertEquals(ProfileForm.ChangePassword(), vm.state().form)
        PasswordField.entries.forEach { assertEquals("", vm.passwordForm().field(it).value) }
        assertTrue(vm.passwordForm().visible.isEmpty())
    }

    @Test
    fun guardarConDatosValidos_enviaSinRecortar_cierraYAvisa() = runTest {
        val vm = create()
        vm.openChangePassword()
        vm.fillPassword(current = " actual ", new = " nueva-123 ")

        vm.savePassword()
        advanceUntilIdle()

        assertEquals(listOf(" actual " to " nueva-123 "), repo.passwords)
        assertNull(vm.state().form)
        assertNull(vm.state().operation)
        assertEquals(ProfileMessage.PasswordChanged, vm.state().message)
        assertEquals(0, logouts)

        vm.consumeMessage()
        assertNull(vm.state().message)
    }

    @Test
    fun camposVacios_sonObligatorios_yNoSeEnvia() = runTest {
        val vm = create()
        vm.openChangePassword()

        vm.savePassword()
        advanceUntilIdle()

        PasswordField.entries.forEach {
            assertEquals("$it", ProfileFieldError.Invalid(FieldError.REQUIRED), vm.passwordError(it))
        }
        assertEquals(1, vm.passwordForm().invalidSubmitCount)
        assertTrue(repo.passwords.isEmpty())
    }

    @Test
    fun nuevaCorta_oRepeticionDistinta_marcaElCampoYNoSeEnvia() = runTest {
        val vm = create()
        vm.openChangePassword()
        vm.fillPassword(new = "1234567", confirmation = "1234567")

        vm.savePassword()
        advanceUntilIdle()
        assertEquals(ProfileFieldError.Invalid(FieldError.PASSWORD_TOO_SHORT), vm.passwordError(PasswordField.New))
        assertNull(vm.passwordError(PasswordField.Current))

        vm.fillPassword(new = "nueva-123", confirmation = "nueva-124")
        vm.savePassword()
        advanceUntilIdle()
        assertNull(vm.passwordError(PasswordField.New))
        assertEquals(ProfileFieldError.Invalid(FieldError.PASSWORDS_DO_NOT_MATCH), vm.passwordError(PasswordField.Confirmation))
        assertTrue(repo.passwords.isEmpty())
    }

    @Test
    fun laActualSoloDebeNoEstarVacia() = runTest {
        val vm = create()
        vm.openChangePassword()
        vm.fillPassword(current = "x")

        vm.savePassword()
        advanceUntilIdle()

        assertEquals(listOf("x" to "nueva-123"), repo.passwords)
    }

    @Test
    fun elErrorApareceAlPerderElFoco_yLaRepeticionSigueALaNueva() = runTest {
        val vm = create()
        vm.openChangePassword()
        vm.onPasswordChange(PasswordField.New, "nueva-123")
        vm.onPasswordChange(PasswordField.Confirmation, "nueva-12")
        assertNull(vm.passwordError(PasswordField.Confirmation))

        vm.onPasswordBlur(PasswordField.Confirmation)
        assertEquals(ProfileFieldError.Invalid(FieldError.PASSWORDS_DO_NOT_MATCH), vm.passwordError(PasswordField.Confirmation))

        vm.onPasswordChange(PasswordField.New, "nueva-12")
        assertNull(vm.passwordError(PasswordField.Confirmation))
    }

    @Test
    fun contrasenaActualIncorrecta_seMarcaEnSuCampo_conservaLoEscrito_yAlCorregirDesaparece() = runTest {
        repo.passwordResult = ProfileResult.Failure(ProfileFailure.WrongCurrentPassword)
        val vm = create()
        vm.openChangePassword()
        vm.fillPassword(current = "mala")

        vm.savePassword()
        advanceUntilIdle()

        assertEquals(ProfileFieldError.WrongCurrentPassword, vm.passwordError(PasswordField.Current))
        assertNull(vm.passwordForm().error)
        assertEquals("mala", vm.passwordForm().field(PasswordField.Current).value)
        assertEquals("nueva-123", vm.passwordForm().field(PasswordField.New).value)
        assertEquals(0, logouts)

        vm.onPasswordChange(PasswordField.Current, "buena")
        assertNull(vm.passwordError(PasswordField.Current))
    }

    @Test
    fun contrasenaDebilSegunElBackend_seMarcaEnLaNueva() = runTest {
        repo.passwordResult = ProfileResult.Failure(ProfileFailure.WeakPassword)
        val vm = create()
        vm.openChangePassword()
        vm.fillPassword()

        vm.savePassword()
        advanceUntilIdle()

        assertEquals(ProfileFieldError.Invalid(FieldError.PASSWORD_TOO_SHORT), vm.passwordError(PasswordField.New))
    }

    @Test
    fun contrasenaSinConexionOConError_avisaEnElFormularioYConservaLoEscrito() = runTest {
        val vm = create()
        for ((failure, expected) in listOf(
            ProfileFailure.Offline to ProfileFormError.NoConnection,
            ProfileFailure.Network to ProfileFormError.NoConnection,
            ProfileFailure.Unknown to ProfileFormError.Generic,
        )) {
            repo.passwordResult = ProfileResult.Failure(failure)
            vm.openChangePassword()
            vm.fillPassword()

            vm.savePassword()
            advanceUntilIdle()

            assertEquals("$failure", expected, vm.passwordForm().error)
            assertEquals("nueva-123", vm.passwordForm().field(PasswordField.Confirmation).value)
            assertNull(vm.state().message)
            vm.onPasswordChange(PasswordField.Current, "otra")
            assertNull(vm.passwordForm().error)
            vm.requestCloseForm()
            vm.confirmDiscard()
        }
    }

    @Test
    fun mostrarYOcultar_esPorCampo() = runTest {
        val vm = create()
        vm.openChangePassword()

        vm.togglePasswordVisibility(PasswordField.New)
        assertEquals(setOf(PasswordField.New), vm.passwordForm().visible)

        vm.togglePasswordVisibility(PasswordField.New)
        assertTrue(vm.passwordForm().visible.isEmpty())
    }

    @Test
    fun guardarContrasenaDosVeces_enviaUnaSola_yDuranteElGuardadoNoSeEditaNiSeCierra() = runTest {
        repo.passwordGate = CompletableDeferred()
        val vm = create()
        vm.openChangePassword()
        vm.fillPassword()

        vm.savePassword()
        vm.savePassword()
        advanceUntilIdle()
        assertEquals(ProfileOperation.SavingPassword, vm.state().operation)
        vm.onPasswordChange(PasswordField.New, "otra")
        vm.back()
        vm.requestLogout()

        assertEquals("nueva-123", vm.passwordForm().field(PasswordField.New).value)
        assertFalse(vm.state().confirmingLogout)
        repo.passwordGate?.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, repo.passwords.size)
        assertNull(vm.state().form)
    }

    @Test
    fun formularioDeContrasena_conCambiosPideDescarte() = runTest {
        val vm = create()
        vm.openChangePassword()
        vm.requestCloseForm()
        assertNull(vm.state().form)

        vm.openChangePassword()
        vm.onPasswordChange(PasswordField.Current, "a")
        vm.requestCloseForm()

        assertTrue(vm.state().confirmingDiscard)
    }

    @Test
    fun lasContrasenasNoAparecenEnElToString() = runTest {
        val vm = create()
        vm.openChangePassword()
        vm.fillPassword(current = "secreto-actual", new = "secreto-nuevo")

        assertFalse(vm.state().toString().contains("secreto"))
    }

    // --- Cerrar sesión (RF-07; T-08) ---

    @Test
    fun cerrarSesion_pideConfirmacion_yConfirmarLlamaUnaVez() = runTest {
        val vm = create()

        vm.requestLogout()
        assertTrue(vm.state().confirmingLogout)
        assertEquals(0, logouts)

        vm.confirmLogout()
        vm.confirmLogout()
        advanceUntilIdle()

        assertEquals(1, logouts)
        assertFalse(vm.state().confirmingLogout)
        // Con éxito la raíz cambia al acceso: los controles siguen deshabilitados.
        assertEquals(ProfileOperation.LoggingOut, vm.state().operation)
        assertNull(vm.state().message)
    }

    @Test
    fun cancelarElCierre_noLlama() = runTest {
        val vm = create()
        vm.requestLogout()

        vm.dismissLogout()
        vm.confirmLogout()
        advanceUntilIdle()

        assertFalse(vm.state().confirmingLogout)
        assertEquals(0, logouts)
    }

    @Test
    fun atrasConLaConfirmacionAbierta_laCancela() = runTest {
        val vm = create()
        vm.requestLogout()

        vm.back()

        assertFalse(vm.state().confirmingLogout)
        assertEquals(0, closes)
        assertEquals(0, logouts)
    }

    @Test
    fun cerrarSesionSinConexion_avisaYSigueEnPerfil() = runTest {
        logoutResult = LogoutResult.NoConnection
        val vm = create()
        vm.requestLogout()

        vm.confirmLogout()
        advanceUntilIdle()

        assertEquals(ProfileMessage.LogoutNeedsConnection, vm.state().message)
        assertNull(vm.state().operation)
        assertEquals(0, closes)
    }

    @Test
    fun cerrarSesionConError_avisoGenerico_tambienSiLanza() = runTest {
        logoutResult = LogoutResult.Unknown
        val vm = create()
        vm.requestLogout()
        vm.confirmLogout()
        advanceUntilIdle()
        assertEquals(ProfileMessage.Generic, vm.state().message)
        assertNull(vm.state().operation)

        vm.consumeMessage()
        logoutError = IllegalStateException("no se pudo borrar la sesión")
        vm.requestLogout()
        vm.confirmLogout()
        advanceUntilIdle()
        assertEquals(ProfileMessage.Generic, vm.state().message)
        assertNull(vm.state().operation)
    }

    @Test
    fun duranteElCierre_nadaMasSePuedeHacer() = runTest {
        logoutGate = CompletableDeferred()
        val vm = create()
        vm.requestLogout()
        vm.confirmLogout()
        advanceUntilIdle()

        vm.openEditName()
        vm.openChangePassword()
        vm.requestLogout()
        vm.back()

        assertNull(vm.state().form)
        assertFalse(vm.state().confirmingLogout)
        assertEquals(0, closes)
        assertEquals(ProfileOperation.LoggingOut, vm.state().operation)
    }

    @Test
    fun conUnFormularioAbierto_noSePideCerrarSesion() = runTest {
        val vm = create()
        vm.openEditName()

        vm.requestLogout()

        assertFalse(vm.state().confirmingLogout)
    }

    @Test
    fun conLaConfirmacionDeCierreAbierta_noSeAbreUnFormulario() = runTest {
        val vm = create()
        vm.requestLogout()

        vm.openEditName()
        vm.openChangePassword()

        assertNull(vm.state().form)
    }
}
