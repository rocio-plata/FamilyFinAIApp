package com.rocioplata.familyfinaiapp.data.notifications

import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsPage
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsRepository
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsResult
import kotlinx.coroutines.flow.first

/**
 * Notificaciones (RF-02, RF-05, RF-07, RF-08). Requieren conexión y no se guardan: sin conexión no se llama al backend.
 * El contador de la campana no es de este repositorio: lo mantiene la cabecera.
 */
class NotificationsRepositoryImpl(
    private val remote: NotificationsRemoteDataSource,
    private val connectivity: ConnectivityObserver,
) : NotificationsRepository {
    override suspend fun list(offset: Int): NotificationsResult<NotificationsPage> = online { remote.list(offset) }

    override suspend fun markRead(id: String): NotificationsResult<Unit> = online { remote.markRead(id) }

    override suspend fun markAllRead(): NotificationsResult<Unit> = online { remote.markAllRead() }

    private suspend fun <T> online(block: suspend () -> NotificationsResult<T>): NotificationsResult<T> =
        if (connectivity.isOnline.first()) block() else NotificationsResult.Failure(NotificationsFailure.Offline)
}
