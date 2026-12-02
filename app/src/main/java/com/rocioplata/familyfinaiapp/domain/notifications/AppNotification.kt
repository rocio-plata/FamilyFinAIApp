package com.rocioplata.familyfinaiapp.domain.notifications

import com.rocioplata.familyfinaiapp.domain.family.ReceivedInvitation
import java.time.Instant

/** Estado actual de una invitación recibida: solo `PENDING` (y vigente) permite aceptarla o rechazarla (RF-03). */
enum class InvitationState { PENDING, ACCEPTED, DECLINED, REVOKED, EXPIRED }

/**
 * Notificación de la cuenta (RF-02). El estado de lectura pertenece a la cuenta, no al dispositivo (RF-08). Ningún
 * modelo guarda ni muestra correos y `toString()` no incluye nombres.
 */
sealed interface AppNotification {
    val id: String
    val createdAt: Instant
    val isRead: Boolean

    /** La misma notificación ya leída. */
    fun asRead(): AppNotification
}

/**
 * Invitación recibida (RF-03). Su [id] coincide con el de [invitation], que es el que usan aceptar y rechazar. El backend
 * la da por leída al responderse, vencer o revocarse; mientras tanto no se marca como leída (RF-05).
 */
data class InvitationReceivedNotification(
    override val id: String,
    override val createdAt: Instant,
    override val isRead: Boolean,
    val invitation: ReceivedInvitation,
    val state: InvitationState,
) : AppNotification {
    override fun asRead() = copy(isRead = true)

    override fun toString() = "InvitationReceivedNotification(id=$id, state=$state, isRead=$isRead)"
}

/**
 * Respuesta a una invitación que la persona envió (RF-04): [accepted] es `true` si la aceptaron y `false` si la
 * rechazaron. [responderName] es nulo si el backend no conoce el nombre de quien respondió.
 */
data class InvitationRespondedNotification(
    override val id: String,
    override val createdAt: Instant,
    override val isRead: Boolean,
    val familyId: String,
    val familyName: String,
    val responderName: String?,
    val accepted: Boolean,
) : AppNotification {
    override fun asRead() = copy(isRead = true)

    override fun toString() = "InvitationRespondedNotification(id=$id, accepted=$accepted, isRead=$isRead)"
}
