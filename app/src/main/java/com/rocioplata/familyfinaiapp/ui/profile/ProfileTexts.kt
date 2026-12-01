package com.rocioplata.familyfinaiapp.ui.profile

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.auth.AuthValidation
import com.rocioplata.familyfinaiapp.ui.auth.message

/** Avisos de una sola vez de «Perfil»; sin conexión y genérico reutilizan los textos de la 003. */
@StringRes
fun ProfileMessage.messageRes(): Int = when (this) {
    ProfileMessage.PasswordChanged -> R.string.profile_password_changed
    ProfileMessage.LogoutNeedsConnection -> R.string.auth_message_logout_needs_connection
    ProfileMessage.Generic -> R.string.auth_message_generic_error
}

@StringRes
fun EmailState.Unavailable.messageRes(): Int =
    if (offline) R.string.profile_email_offline else R.string.profile_email_error

/** Las reglas locales reutilizan los textos de la 003, cuyos límites salen de [AuthValidation]. */
@Composable
fun ProfileFieldError.message(): String = when (this) {
    is ProfileFieldError.Invalid -> error.message()
    ProfileFieldError.NameRejected ->
        stringResource(R.string.profile_error_name_rejected, AuthValidation.MAX_DISPLAY_NAME_LENGTH)
    ProfileFieldError.WrongCurrentPassword -> stringResource(R.string.profile_error_wrong_current_password)
}

/** Sin conexión y genérico son los de la 003. */
@StringRes
fun ProfileFormError.messageRes(): Int = when (this) {
    ProfileFormError.NoConnection -> R.string.auth_message_no_connection
    ProfileFormError.Generic -> R.string.auth_message_generic_error
}

@StringRes
fun PasswordField.labelRes(): Int = when (this) {
    PasswordField.Current -> R.string.profile_field_current_password
    PasswordField.New -> R.string.profile_field_new_password
    PasswordField.Confirmation -> R.string.profile_field_password_confirmation
}
