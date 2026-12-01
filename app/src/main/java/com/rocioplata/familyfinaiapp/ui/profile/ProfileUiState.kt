package com.rocioplata.familyfinaiapp.ui.profile

import com.rocioplata.familyfinaiapp.domain.auth.FieldError

/** Correo de la cuenta (RF-02, RF-03 de la 011). Solo vive en memoria. */
sealed interface EmailState {
    data object Loading : EmailState

    data class Loaded(val email: String) : EmailState {
        override fun toString() = "Loaded"
    }

    /** No se pudo consultar: [offline] distingue «sin conexión» de otro error. Siempre con «Reintentar». */
    data class Unavailable(val offline: Boolean) : EmailState
}

/** Error junto a un campo: una regla de validación local o un rechazo del backend. */
sealed interface ProfileFieldError {
    data class Invalid(val error: FieldError) : ProfileFieldError

    /** El backend rechazó el nombre aunque cumplía las reglas locales. */
    data object NameRejected : ProfileFieldError

    /** La contraseña actual no es correcta (RF-06). */
    data object WrongCurrentPassword : ProfileFieldError
}

/** [value] es lo escrito sin recortar; [error] solo aparece tras perder el foco o guardar ([touched]), como en la 003. */
data class ProfileFieldState(
    val value: String = "",
    val touched: Boolean = false,
    val error: ProfileFieldError? = null,
) {
    // Evita que una contraseña acabe en logs por un toString accidental.
    override fun toString(): String = "ProfileFieldState(touched=$touched, error=$error)"
}

/** Error del formulario que no es de un campo: se muestra en el propio formulario, que sigue abierto (RF-08). */
enum class ProfileFormError { NoConnection, Generic }

enum class PasswordField { Current, New, Confirmation }

sealed interface ProfileForm {
    val error: ProfileFormError?

    /** Aumenta con cada guardado rechazado por la validación: la pantalla lleva el foco al primer error. */
    val invalidSubmitCount: Int

    /** Hay algo escrito que se perdería al salir. */
    val hasChanges: Boolean

    /** «Editar nombre» (RF-04); [initial] es el nombre con el que se abrió. */
    data class EditName(
        val initial: String,
        val name: ProfileFieldState,
        override val error: ProfileFormError? = null,
        override val invalidSubmitCount: Int = 0,
    ) : ProfileForm {
        override val hasChanges: Boolean get() = name.value != initial
    }

    /** «Cambiar contraseña» (RF-05, RF-06); por defecto las tres se muestran ocultas. */
    data class ChangePassword(
        val fields: Map<PasswordField, ProfileFieldState> = emptyMap(),
        val visible: Set<PasswordField> = emptySet(),
        override val error: ProfileFormError? = null,
        override val invalidSubmitCount: Int = 0,
    ) : ProfileForm {
        fun field(field: PasswordField): ProfileFieldState = fields[field] ?: ProfileFieldState()

        override val hasChanges: Boolean get() = fields.values.any { it.value.isNotEmpty() }

        override fun toString(): String = "ChangePassword(error=$error)"
    }
}

/** La única operación de cambio en curso (RF-09). */
enum class ProfileOperation { SavingName, SavingPassword, LoggingOut }

/** Aviso de una sola vez sobre «Perfil». */
enum class ProfileMessage { PasswordChanged, LogoutNeedsConnection, Generic }

data class ProfileUiState(
    /** Nombre de la cabecera: se ve de inmediato y sin conexión (RF-03). */
    val displayName: String? = null,
    val email: EmailState = EmailState.Loading,
    val form: ProfileForm? = null,
    /** Se pidió salir del formulario con cambios: se muestra la confirmación de descarte. */
    val confirmingDiscard: Boolean = false,
    /** Confirmación de «Cerrar sesión» abierta (RF-07). */
    val confirmingLogout: Boolean = false,
    val operation: ProfileOperation? = null,
    val message: ProfileMessage? = null,
) {
    val isBusy: Boolean get() = operation != null
}
