package com.rocioplata.familyfinaiapp.domain.notifications

/**
 * Notificaciones de la cuenta (RF-02, RF-05, RF-07). Todo requiere conexión y no se guarda nada en el dispositivo
 * (RF-08): sin conexión cada operación devuelve [NotificationsFailure.Offline] sin llamar al backend.
 */
interface NotificationsRepository {
    /** Una página de la lista, de la más reciente a la más antigua; [offset] 0 es la primera. */
    suspend fun list(offset: Int): NotificationsResult<NotificationsPage>

    /** Marca una notificación como leída (idempotente). */
    suspend fun markRead(id: String): NotificationsResult<Unit>

    /** Marca todas como leídas; no afecta a las invitaciones recibidas pendientes. */
    suspend fun markAllRead(): NotificationsResult<Unit>
}

/**
 * Una página ya sin los tipos que la app no conoce. [nextOffset] es el desplazamiento de la página siguiente o nulo si
 * no hay más; cuenta lo que devolvió el backend, no lo que se muestra.
 */
data class NotificationsPage(
    val items: List<AppNotification>,
    val nextOffset: Int?,
)

sealed interface NotificationsFailure {
    /** No hay conexión; se devuelve sin llamar al backend. */
    data object Offline : NotificationsFailure
    data object Network : NotificationsFailure

    /** La notificación no existe o es de otra persona. */
    data object NotFound : NotificationsFailure
    data object Unauthorized : NotificationsFailure

    /** Respuesta que la app no puede interpretar o identificador inválido. */
    data object InvalidData : NotificationsFailure
    data object Unknown : NotificationsFailure
}

/** Resultado de una operación: los fallos de red o de servidor nunca se lanzan. */
sealed interface NotificationsResult<out T> {
    data class Success<out T>(val value: T) : NotificationsResult<T>
    data class Failure(val failure: NotificationsFailure) : NotificationsResult<Nothing>
}
