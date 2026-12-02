package com.rocioplata.familyfinaiapp.domain.family

/**
 * Invitaciones recibidas (RF-18 a RF-21). Sin guardar nada: el contador de la cabecera (notificaciones sin leer, 012)
 * baja en 1 tras cada respuesta.
 */
interface InvitationsRepository {
    /** Las pendientes y vigentes del usuario. Se retira con la pantalla «Invitaciones» (T-12 de la 012). */
    suspend fun received(): FamilyAccessResult<List<ReceivedInvitation>>

    /** Acepta: la familia se añade a la cabecera con lo que dice la invitación y se refresca para completarla. */
    suspend fun accept(invitation: ReceivedInvitation): FamilyAccessResult<Unit>

    suspend fun decline(invitationId: String): FamilyAccessResult<Unit>
}
