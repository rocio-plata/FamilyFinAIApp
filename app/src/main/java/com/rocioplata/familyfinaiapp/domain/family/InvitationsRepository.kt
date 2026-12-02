package com.rocioplata.familyfinaiapp.domain.family

/**
 * Invitaciones recibidas (RF-18 a RF-21). Sin guardar nada: el contador de la cabecera (notificaciones sin leer, 012)
 * baja en 1 tras cada respuesta.
 */
interface InvitationsRepository {
    /** Acepta: la familia se añade a la cabecera con lo que dice la invitación y se refresca para completarla. */
    suspend fun accept(invitation: ReceivedInvitation): FamilyAccessResult<Unit>

    suspend fun decline(invitationId: String): FamilyAccessResult<Unit>
}
