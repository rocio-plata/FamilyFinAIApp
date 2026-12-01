package com.rocioplata.familyfinaiapp.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rocioplata.familyfinaiapp.domain.auth.AuthValidation
import com.rocioplata.familyfinaiapp.domain.auth.FieldError
import com.rocioplata.familyfinaiapp.domain.header.HeaderRepository
import com.rocioplata.familyfinaiapp.domain.profile.ProfileFailure
import com.rocioplata.familyfinaiapp.domain.profile.ProfileRepository
import com.rocioplata.familyfinaiapp.domain.profile.ProfileResult
import com.rocioplata.familyfinaiapp.session.LogoutResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Estado de «Perfil» (011). Vive solo en memoria, sin `SavedStateHandle`, para que las contraseñas nunca acaben en el
 * estado guardado; sobrevive a la recreación de la pantalla (CA-15). Se crea con una clave por apertura de la ruta.
 *
 * El nombre es siempre el de la cabecera (RF-03); el correo se consulta al crearse y con [reload]. Solo hay una
 * operación de cambio a la vez, fijada antes de lanzar la corrutina (RF-09). [logout] es el cierre de sesión de la 003
 * (`SessionManager.logout`); con éxito la raíz cambia al acceso. [onClose] cierra «Perfil».
 */
class ProfileViewModel(
    private val profile: ProfileRepository,
    header: HeaderRepository,
    private val logout: suspend () -> LogoutResult,
    private val onClose: () -> Unit,
) : ViewModel() {
    private val state = MutableStateFlow(ProfileUiState())
    val uiState: StateFlow<ProfileUiState> = state.asStateFlow()

    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            header.header.map { it.displayName?.value }.distinctUntilChanged().collect { name ->
                state.update { it.copy(displayName = name) }
            }
        }
        reload()
    }

    /**
     * Vuelve a consultar el correo: al abrir, al volver a primer plano, al recuperar la conexión y con «Reintentar».
     * Se ignora si ya hay una consulta en curso. Un correo ya mostrado no se pierde por un fallo posterior.
     */
    fun reload() {
        if (loadJob?.isActive == true) return
        state.update { if (it.email is EmailState.Unavailable) it.copy(email = EmailState.Loading) else it }
        loadJob = viewModelScope.launch {
            val result = profile.load()
            state.update { current ->
                when (result) {
                    is ProfileResult.Success -> current.copy(email = EmailState.Loaded(result.value.email))
                    is ProfileResult.Failure ->
                        if (current.email is EmailState.Loaded) current else current.copy(email = result.failure.toEmailState())
                }
            }
        }
    }

    // --- Editar nombre (RF-04) ---

    fun openEditName() {
        state.update { current ->
            if (!current.canOpenForm) return@update current
            val initial = current.displayName.orEmpty()
            current.copy(form = ProfileForm.EditName(initial = initial, name = ProfileFieldState(value = initial)))
        }
    }

    fun onNameChange(text: String) = updateNameForm { form ->
        val name = form.name.copy(value = text.take(AuthValidation.MAX_DISPLAY_NAME_LENGTH))
        // Una vez mostrado el error, sigue a lo que se escribe.
        form.copy(name = if (name.touched) name.validated() else name.copy(error = null), error = null)
    }

    /** El campo tuvo foco y lo perdió: se valida y se muestra su error. */
    fun onNameBlur() = updateNameForm { form -> form.copy(name = form.name.validated()) }

    /** Valida y guarda; el mismo nombre (tras recortar) cierra sin llamar al backend. */
    fun saveName() {
        val current = state.value
        val form = current.form as? ProfileForm.EditName ?: return
        if (current.isBusy || current.confirmingDiscard) return
        val name = form.name.validated()
        if (name.error != null) {
            state.value = current.copy(form = form.copy(name = name, invalidSubmitCount = form.invalidSubmitCount + 1))
            return
        }
        val trimmed = name.value.trim()
        if (trimmed == form.initial.trim()) {
            state.value = current.copy(form = null)
            return
        }
        state.value = current.copy(form = form.copy(name = name, error = null), operation = ProfileOperation.SavingName)
        viewModelScope.launch {
            val result = try {
                profile.updateDisplayName(trimmed)
            } finally {
                state.update { it.copy(operation = null) }
            }
            state.update { latest ->
                val open = latest.form as? ProfileForm.EditName ?: return@update latest
                when (result) {
                    is ProfileResult.Success -> latest.copy(form = null)
                    is ProfileResult.Failure -> when (result.failure) {
                        ProfileFailure.InvalidDisplayName ->
                            latest.copy(form = open.copy(name = open.name.copy(touched = true, error = ProfileFieldError.NameRejected)))
                        else -> latest.copy(form = open.copy(error = result.failure.toFormError()))
                    }
                }
            }
        }
    }

    // --- Cambiar contraseña (RF-05, RF-06) ---

    fun openChangePassword() {
        state.update { current -> if (current.canOpenForm) current.copy(form = ProfileForm.ChangePassword()) else current }
    }

    /** Las contraseñas se guardan tal cual, sin recortar. */
    fun onPasswordChange(field: PasswordField, text: String) = updatePasswordForm { form ->
        var next = form.withField(field) { it.copy(value = text) }
        // Una vez mostrado el error, sigue a lo que se escribe; la repetición depende también de la nueva.
        if (next.field(field).touched) next = next.validated(field)
        if (field == PasswordField.New && next.field(PasswordField.Confirmation).touched) {
            next = next.validated(PasswordField.Confirmation)
        }
        next.copy(error = null)
    }

    fun onPasswordBlur(field: PasswordField) = updatePasswordForm { form -> form.validated(field) }

    fun togglePasswordVisibility(field: PasswordField) {
        state.update { current ->
            val form = current.form as? ProfileForm.ChangePassword ?: return@update current
            val visible = if (field in form.visible) form.visible - field else form.visible + field
            current.copy(form = form.copy(visible = visible))
        }
    }

    fun savePassword() {
        val current = state.value
        val form = current.form as? ProfileForm.ChangePassword ?: return
        if (current.isBusy || current.confirmingDiscard) return
        val validated = PasswordField.entries.fold(form) { f, field -> f.validated(field) }
        if (PasswordField.entries.any { validated.field(it).error != null }) {
            state.value = current.copy(form = validated.copy(invalidSubmitCount = validated.invalidSubmitCount + 1))
            return
        }
        state.value = current.copy(form = validated.copy(error = null), operation = ProfileOperation.SavingPassword)
        viewModelScope.launch {
            val result = try {
                profile.changePassword(validated.field(PasswordField.Current).value, validated.field(PasswordField.New).value)
            } finally {
                state.update { it.copy(operation = null) }
            }
            state.update { latest ->
                val open = latest.form as? ProfileForm.ChangePassword ?: return@update latest
                when (result) {
                    is ProfileResult.Success -> latest.copy(form = null, message = ProfileMessage.PasswordChanged)
                    is ProfileResult.Failure -> when (result.failure) {
                        ProfileFailure.WrongCurrentPassword -> latest.copy(
                            form = open.withField(PasswordField.Current) {
                                it.copy(touched = true, error = ProfileFieldError.WrongCurrentPassword)
                            },
                        )
                        ProfileFailure.WeakPassword -> latest.copy(
                            form = open.withField(PasswordField.New) {
                                it.copy(touched = true, error = ProfileFieldError.Invalid(FieldError.PASSWORD_TOO_SHORT))
                            },
                        )
                        else -> latest.copy(form = open.copy(error = result.failure.toFormError()))
                    }
                }
            }
        }
    }

    // --- Cerrar sesión (RF-07) ---

    fun requestLogout() {
        state.update { current -> if (current.canOpenForm) current.copy(confirmingLogout = true) else current }
    }

    fun dismissLogout() {
        state.update { it.copy(confirmingLogout = false) }
    }

    /** Cierra la sesión de la 003. Con éxito la raíz cambia al acceso, así que los controles no se rehabilitan. */
    fun confirmLogout() {
        val current = state.value
        if (!current.confirmingLogout || current.isBusy) return
        state.value = current.copy(confirmingLogout = false, operation = ProfileOperation.LoggingOut)
        viewModelScope.launch {
            val result = try {
                logout()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // `logout` no lanza por red o servidor, pero borrar la sesión cifrada puede fallar.
                LogoutResult.Unknown
            }
            when (result) {
                LogoutResult.Success -> Unit
                LogoutResult.NoConnection ->
                    state.update { it.copy(operation = null, message = ProfileMessage.LogoutNeedsConnection) }
                LogoutResult.Unknown -> state.update { it.copy(operation = null, message = ProfileMessage.Generic) }
            }
        }
    }

    // --- Salir de un formulario y atrás ---

    /** Cancelar o atrás en un formulario: con cambios pide confirmar el descarte; durante un guardado no hace nada. */
    fun requestCloseForm() {
        val current = state.value
        val form = current.form ?: return
        if (current.isBusy || current.confirmingDiscard) return
        state.value = if (form.hasChanges) current.copy(confirmingDiscard = true) else current.copy(form = null)
    }

    fun confirmDiscard() {
        state.update { if (it.confirmingDiscard) it.copy(form = null, confirmingDiscard = false) else it }
    }

    /** Seguir en el formulario con lo escrito. */
    fun dismissDiscard() {
        state.update { it.copy(confirmingDiscard = false) }
    }

    /**
     * Atrás del sistema o la flecha de «Perfil»: cierra lo que esté abierto encima, de uno en uno, y si no hay nada
     * cierra «Perfil». Durante una operación de cambio no hace nada.
     */
    fun back() {
        val current = state.value
        when {
            current.isBusy -> Unit
            current.confirmingDiscard -> dismissDiscard()
            current.form != null -> requestCloseForm()
            current.confirmingLogout -> dismissLogout()
            else -> onClose()
        }
    }

    fun consumeMessage() {
        state.update { it.copy(message = null) }
    }

    private val ProfileUiState.canOpenForm: Boolean
        get() = form == null && !isBusy && !confirmingLogout

    private fun updateNameForm(change: (ProfileForm.EditName) -> ProfileForm.EditName) {
        state.update { current ->
            val form = current.form as? ProfileForm.EditName ?: return@update current
            if (current.isBusy || current.confirmingDiscard) current else current.copy(form = change(form))
        }
    }

    private fun updatePasswordForm(change: (ProfileForm.ChangePassword) -> ProfileForm.ChangePassword) {
        state.update { current ->
            val form = current.form as? ProfileForm.ChangePassword ?: return@update current
            if (current.isBusy || current.confirmingDiscard) current else current.copy(form = change(form))
        }
    }

    private fun ProfileForm.ChangePassword.withField(
        field: PasswordField,
        change: (ProfileFieldState) -> ProfileFieldState,
    ): ProfileForm.ChangePassword = copy(fields = fields + (field to change(field(field))))

    // La actual solo debe no estar vacía (como en el login); la nueva y su repetición siguen las reglas del registro.
    private fun ProfileForm.ChangePassword.validated(field: PasswordField): ProfileForm.ChangePassword {
        val value = field(field).value
        val fieldError = when (field) {
            PasswordField.Current -> AuthValidation.validateLoginPassword(value)
            PasswordField.New -> AuthValidation.validateNewPassword(value)
            PasswordField.Confirmation ->
                AuthValidation.validatePasswordConfirmation(field(PasswordField.New).value, value)
        }
        return withField(field) { it.copy(touched = true, error = fieldError?.let { e -> ProfileFieldError.Invalid(e) }) }
    }

    private fun ProfileFieldState.validated(): ProfileFieldState =
        copy(touched = true, error = AuthValidation.validateDisplayName(value)?.let { ProfileFieldError.Invalid(it) })

    private fun ProfileFailure.toEmailState(): EmailState =
        EmailState.Unavailable(offline = this == ProfileFailure.Offline || this == ProfileFailure.Network)

    private fun ProfileFailure.toFormError(): ProfileFormError =
        if (this == ProfileFailure.Offline || this == ProfileFailure.Network) ProfileFormError.NoConnection else ProfileFormError.Generic
}
