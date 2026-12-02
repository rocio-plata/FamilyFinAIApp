package com.rocioplata.familyfinaiapp.data.family

import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessResult
import com.rocioplata.familyfinaiapp.domain.family.InvitationsRepository
import com.rocioplata.familyfinaiapp.domain.family.ReceivedInvitation
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.header.HeaderRepository
import kotlinx.coroutines.flow.first

/**
 * Invitaciones recibidas (RF-18 a RF-21). Requieren conexión y no se guardan (RF-25). El contador de la cabecera ya no
 * cuenta invitaciones sino notificaciones sin leer (012): aquí solo baja en 1 tras cada respuesta correcta y la cifra
 * exacta la fija el backend en el siguiente refresco. `received()` solo lo usa la pantalla «Invitaciones» y se retira con
 * ella (T-12 de la 012).
 */
class InvitationsRepositoryImpl(
    private val remote: FamilyAccessRemoteDataSource,
    private val header: HeaderRepository,
    private val connectivity: ConnectivityObserver,
) : InvitationsRepository {
    override suspend fun received(): FamilyAccessResult<List<ReceivedInvitation>> = online { remote.receivedInvitations() }

    override suspend fun accept(invitation: ReceivedInvitation): FamilyAccessResult<Unit> = online {
        val result = remote.acceptInvitation(invitation.id)
        if (result is FamilyAccessResult.Success) {
            // La respuesta no trae la familia: se añade con lo que dice la invitación (sin moneda ni número de
            // miembros, que el refresco completa). Sin moneda no se puede registrar un movimiento.
            header.addFamily(Family(invitation.familyId, invitation.familyName, invitation.role))
            decrementCount()
            // El resultado no importa: la familia ya está en la lista y el refresco solo la completa.
            header.refresh()
        }
        result
    }

    override suspend fun decline(invitationId: String): FamilyAccessResult<Unit> = online {
        val result = remote.declineInvitation(invitationId)
        if (result is FamilyAccessResult.Success) decrementCount()
        result
    }

    private suspend fun decrementCount() {
        val count = header.header.first().unreadNotifications?.value ?: return
        header.setUnreadNotifications((count - 1).coerceAtLeast(0))
    }

    private suspend fun <T> online(block: suspend () -> FamilyAccessResult<T>): FamilyAccessResult<T> =
        if (connectivity.isOnline.first()) block() else FamilyAccessResult.Failure(FamilyAccessFailure.Offline)
}
