package com.rocioplata.familyfinaiapp.ui.notifications

import androidx.annotation.StringRes
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure

/** Mensaje de cada fallo al cargar o marcar notificaciones. */
@StringRes
fun NotificationsFailure.messageRes(): Int = when (this) {
    NotificationsFailure.Offline -> R.string.notifications_error_offline
    NotificationsFailure.Network -> R.string.notifications_error_network
    NotificationsFailure.NotFound -> R.string.notifications_error_not_found
    NotificationsFailure.Unauthorized, NotificationsFailure.InvalidData, NotificationsFailure.Unknown ->
        R.string.notifications_error_generic
}
