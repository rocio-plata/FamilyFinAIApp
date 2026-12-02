package com.rocioplata.familyfinaiapp.ui.notifications

import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.domain.family.ReceivedInvitation
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.notifications.AppNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationReceivedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationRespondedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import java.time.Instant

/** Una fila de «Notificaciones» (RF-02). [isRead] se muestra también con texto o icono, no solo con color. */
sealed interface NotificationRow {
    val id: String
    val createdAt: Instant
    val isRead: Boolean
}

/**
 * Invitación recibida (RF-03). [invitedByName] nulo: la interfaz usa un texto genérico. Solo [state] `PENDING` permite
 * responder: las demás indican cómo terminó la invitación.
 */
data class InvitationRow(
    override val id: String,
    override val createdAt: Instant,
    override val isRead: Boolean,
    val familyId: String,
    val familyName: String,
    val invitedByName: String?,
    val role: FamilyRole,
    val expiresAt: Instant,
    val state: InvitationState,
) : NotificationRow {
    val canRespond: Boolean get() = state == InvitationState.PENDING

    internal fun toInvitation() = ReceivedInvitation(id, familyId, familyName, invitedByName, role, expiresAt)
}

/** Respuesta a una invitación enviada (RF-04), sin acciones. [responderName] nulo: texto genérico. */
data class ResponseRow(
    override val id: String,
    override val createdAt: Instant,
    override val isRead: Boolean,
    val familyId: String,
    val familyName: String,
    val responderName: String?,
    val accepted: Boolean,
) : NotificationRow

sealed interface NotificationsSection {
    /** Sin lista todavía. */
    data object Loading : NotificationsSection

    /** Sin lista y la carga falló: error con «Reintentar» (RF-07). */
    data class Error(val failure: NotificationsFailure) : NotificationsSection

    /** Sin notificaciones (RF-01). */
    data object Empty : NotificationsSection

    /**
     * La lista. [nextOffset] es la página siguiente o nulo si no hay más; [loadMoreFailure] indica que la última página
     * extra falló y el pie ofrece «Reintentar» (no se vuelve a pedir sola).
     */
    data class Content(
        val rows: List<NotificationRow>,
        val nextOffset: Int? = null,
        val isLoadingMore: Boolean = false,
        val loadMoreFailure: NotificationsFailure? = null,
    ) : NotificationsSection
}

/** Aviso de una sola vez que la pantalla muestra y consume. */
sealed interface NotificationsEvent {
    /** Falló una carga o una operación de lectura. */
    data class Failed(val failure: NotificationsFailure) : NotificationsEvent

    /** Se aceptó una invitación: ofrece «Cambiar a esta familia» (RF-03, 009 RF-19). */
    data class Accepted(val familyId: String, val familyName: String) : NotificationsEvent

    data object Declined : NotificationsEvent

    /** Falló aceptar o rechazar (009 RF-21). */
    data class RespondFailed(val failure: FamilyAccessFailure) : NotificationsEvent
}

data class NotificationsUiState(
    val section: NotificationsSection = NotificationsSection.Loading,
    /** Recargando la lista con otra ya visible. */
    val isRefreshing: Boolean = false,
    /** Invitación que se está aceptando o rechazando; solo hay una operación a la vez. */
    val busyId: String? = null,
    /** Rechazo pendiente de confirmar (009 RF-20). */
    val pendingDecline: InvitationRow? = null,
    /** «Marcar todas como leídas» en curso (RF-05); solo una operación de cambio a la vez. */
    val isMarkingAll: Boolean = false,
    val event: NotificationsEvent? = null,
) {
    val isBusy: Boolean get() = busyId != null
}

internal fun AppNotification.toRow(): NotificationRow = when (this) {
    is InvitationReceivedNotification -> InvitationRow(
        id, createdAt, isRead, invitation.familyId, invitation.familyName, invitation.invitedByName,
        invitation.role, invitation.expiresAt, state,
    )
    is InvitationRespondedNotification -> ResponseRow(id, createdAt, isRead, familyId, familyName, responderName, accepted)
}
