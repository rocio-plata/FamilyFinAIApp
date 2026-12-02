package com.rocioplata.familyfinaiapp.ui.notifications

import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessResult
import com.rocioplata.familyfinaiapp.domain.family.InvitationsRepository
import com.rocioplata.familyfinaiapp.domain.family.ReceivedInvitation
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.notifications.AppNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationReceivedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationRespondedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsPage
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsRepository
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsResult
import kotlinx.coroutines.CompletableDeferred
import java.time.Instant

/** Falsos compartidos por los tests de «Notificaciones». */

internal fun received(
    id: String,
    createdAt: String = "2026-12-01T10:00:00Z",
    isRead: Boolean = false,
    state: InvitationState = InvitationState.PENDING,
    familyId: String = "f-$id",
) = InvitationReceivedNotification(
    id = id,
    createdAt = Instant.parse(createdAt),
    isRead = isRead,
    invitation = ReceivedInvitation(id, familyId, "Familia $id", "Carolina", FamilyRole.MEMBER, Instant.parse("2026-12-08T10:00:00Z")),
    state = state,
)

internal fun responded(
    id: String,
    accepted: Boolean = true,
    createdAt: String = "2026-11-30T10:00:00Z",
    isRead: Boolean = false,
) = InvitationRespondedNotification(id, Instant.parse(createdAt), isRead, "f-$id", "Familia $id", "Persona", accepted)

/**
 * Repositorio falso con paginación: [server] es lo que tiene el backend, en orden; [hidden] son ids que la app no
 * muestra (tipos desconocidos), que el backend cuenta igual en la página.
 */
internal class FakeNotificationsRepository(initial: List<AppNotification> = emptyList(), var pageSize: Int = 20) : NotificationsRepository {
    val server = initial.toMutableList()
    val hidden = mutableSetOf<String>()
    var listFailure: NotificationsFailure? = null

    /** Si no es nulo, las páginas con offset > 0 fallan con este fallo. */
    var moreFailure: NotificationsFailure? = null
    var markFailure: NotificationsFailure? = null
    val listOffsets = mutableListOf<Int>()
    val markedRead = mutableListOf<String>()
    var markAllCalls = 0
    var listGate: CompletableDeferred<Unit>? = null
    var markGate: CompletableDeferred<Unit>? = null

    override suspend fun list(offset: Int): NotificationsResult<NotificationsPage> {
        listOffsets += offset
        listGate?.await()
        listFailure?.let { return NotificationsResult.Failure(it) }
        if (offset > 0) moreFailure?.let { return NotificationsResult.Failure(it) }
        val raw = server.drop(offset).take(pageSize)
        val next = (offset + raw.size).takeIf { raw.isNotEmpty() && it < server.size }
        return NotificationsResult.Success(NotificationsPage(raw.filter { it.id !in hidden }, next))
    }

    override suspend fun markRead(id: String): NotificationsResult<Unit> {
        markedRead += id
        markGate?.await()
        markFailure?.let { return NotificationsResult.Failure(it) }
        val index = server.indexOfFirst { it.id == id }
        if (index >= 0) server[index] = server[index].asRead()
        return NotificationsResult.Success(Unit)
    }

    override suspend fun markAllRead(): NotificationsResult<Unit> {
        markAllCalls++
        markGate?.await()
        markFailure?.let { return NotificationsResult.Failure(it) }
        for (i in server.indices) {
            val item = server[i]
            // Las invitaciones pendientes siguen sin leer (BG-03).
            if (!(item is InvitationReceivedNotification && item.state == InvitationState.PENDING)) server[i] = item.asRead()
        }
        return NotificationsResult.Success(Unit)
    }
}

/**
 * Responder invitaciones: al aceptar o rechazar con éxito cambia el estado de la notificación en [notifications] (el
 * backend la da por leída); con [failure] devuelve el fallo y, si [invalidatesOnFailure] no es nulo, deja la invitación en
 * ese estado (revocada, vencida…).
 */
internal class FakeInvitationsResponder(private val notifications: FakeNotificationsRepository) : InvitationsRepository {
    var failure: FamilyAccessFailure? = null
    var invalidatesOnFailure: InvitationState? = null
    var gate: CompletableDeferred<Unit>? = null
    val accepted = mutableListOf<String>()
    val declined = mutableListOf<String>()

    override suspend fun received(): FamilyAccessResult<List<ReceivedInvitation>> = error("no se usa")

    override suspend fun accept(invitation: ReceivedInvitation): FamilyAccessResult<Unit> {
        accepted += invitation.id
        return answer(invitation.id, InvitationState.ACCEPTED)
    }

    override suspend fun decline(invitationId: String): FamilyAccessResult<Unit> {
        declined += invitationId
        return answer(invitationId, InvitationState.DECLINED)
    }

    private suspend fun answer(id: String, newState: InvitationState): FamilyAccessResult<Unit> {
        gate?.await()
        failure?.let {
            invalidatesOnFailure?.let { state -> setState(id, state) }
            return FamilyAccessResult.Failure(it)
        }
        setState(id, newState)
        return FamilyAccessResult.Success(Unit)
    }

    private fun setState(id: String, newState: InvitationState) {
        val index = notifications.server.indexOfFirst { it.id == id }
        val item = notifications.server[index] as InvitationReceivedNotification
        notifications.server[index] = item.copy(state = newState, isRead = true)
    }
}
