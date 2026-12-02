package com.rocioplata.familyfinaiapp.data.notifications

import com.rocioplata.familyfinaiapp.domain.family.ReceivedInvitation
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.notifications.AppNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationReceivedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationRespondedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsPage
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendPathSegments
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * Llamadas de notificaciones (contrato §3.3 «Notificaciones»; brechas en `BACKEND_GAPS.md`). [client] es el cliente
 * autenticado. Nunca lanza por red o servidor; relanza la cancelación. De los cuerpos de error solo se lee `error`, y de
 * las notificaciones nunca se lee un correo.
 */
class NotificationsRemoteDataSource(
    private val client: HttpClient,
    private val baseUrl: String,
) {
    suspend fun list(offset: Int): NotificationsResult<NotificationsPage> =
        send(HttpStatusCode.OK, request = {
            client.get {
                path("me", "notifications")
                parameter("limit", PAGE_SIZE)
                parameter("offset", offset)
                applyTimeouts()
            }
        }) { dto: PageDto ->
            val items = ArrayList<AppNotification>(dto.items.size)
            for (item in dto.items) {
                when (val mapped = item.toDomain()) {
                    is Mapped.Item -> items += mapped.notification
                    Mapped.Skipped -> Unit
                    Mapped.Invalid -> return@send NotificationsResult.Failure(NotificationsFailure.InvalidData)
                }
            }
            // La página siguiente cuenta lo que mandó el backend, no lo que se muestra; sin elementos no hay más.
            val next = (offset + dto.items.size).takeIf { dto.items.isNotEmpty() && it < dto.total }
            NotificationsResult.Success(NotificationsPage(items, next))
        }

    // Sin cuerpo ni `Content-Type`: el backend responde `500` a un POST con la cabecera y el cuerpo vacío (BG-08 de la 006).
    suspend fun markRead(id: String): NotificationsResult<Unit> =
        sendDiscardingBody(HttpStatusCode.NoContent) {
            client.post { path("me", "notifications", id, "read"); applyTimeouts() }
        }

    suspend fun markAllRead(): NotificationsResult<Unit> =
        sendDiscardingBody(HttpStatusCode.NoContent) {
            client.post { path("me", "notifications", "read-all"); applyTimeouts() }
        }

    private fun HttpRequestBuilder.path(vararg segments: String) {
        url {
            takeFrom(baseUrl.trimEnd('/'))
            appendPathSegments(*segments, encodeSlash = true)
        }
    }

    private fun HttpRequestBuilder.applyTimeouts() {
        timeout {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

    private suspend inline fun <reified D, T> send(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
        map: (D) -> NotificationsResult<T>,
    ): NotificationsResult<T> {
        val response = when (val call = call(expected, request)) {
            is NotificationsResult.Failure -> return call
            is NotificationsResult.Success -> call.value
        }
        return try {
            map(response.body<D>())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            NotificationsResult.Failure(NotificationsFailure.InvalidData)
        }
    }

    private suspend inline fun sendDiscardingBody(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
    ): NotificationsResult<Unit> = when (val call = call(expected, request)) {
        is NotificationsResult.Failure -> call
        is NotificationsResult.Success -> NotificationsResult.Success(Unit)
    }

    private suspend inline fun call(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
    ): NotificationsResult<HttpResponse> {
        val response = try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return NotificationsResult.Failure(NotificationsFailure.Network)
        } catch (e: Exception) {
            return NotificationsResult.Failure(NotificationsFailure.Unknown)
        }
        return if (response.status == expected) {
            NotificationsResult.Success(response)
        } else {
            NotificationsResult.Failure(failureOf(response))
        }
    }

    // Solo se interpreta `error`; `message` no se lee ni se registra.
    private suspend fun failureOf(response: HttpResponse): NotificationsFailure {
        val code = try {
            response.body<ErrorDto>().error
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return when {
            code == "FAMILY_ACCESS.NOTIFICATION_NOT_FOUND" -> NotificationsFailure.NotFound
            code == "FAMILY_ACCESS.INVALID_NOTIFICATION_ID" -> NotificationsFailure.InvalidData
            response.status == HttpStatusCode.Unauthorized -> NotificationsFailure.Unauthorized
            else -> NotificationsFailure.Unknown
        }
    }

    /** Resultado de interpretar una notificación: la que la app muestra, una que no conoce o una malformada. */
    private sealed interface Mapped {
        data class Item(val notification: AppNotification) : Mapped
        data object Skipped : Mapped
        data object Invalid : Mapped
    }

    // `family`, `actor` e `invitation` son opcionales en el DTO: un tipo futuro puede no traerlos y no debe romper la lista.
    private fun NotificationDto.toDomain(): Mapped {
        if (type !in KNOWN_TYPES) return Mapped.Skipped
        val created = instantOrNull(createdAt) ?: return Mapped.Invalid
        val family = family ?: return Mapped.Invalid
        val actorName = actor?.displayName
        return when (type) {
            RECEIVED -> {
                val detail = invitation ?: return Mapped.Invalid
                val role = FamilyRole.entries.firstOrNull { it.name == detail.role } ?: return Mapped.Invalid
                val expires = instantOrNull(detail.expiresAt) ?: return Mapped.Invalid
                // Un estado que la app no conoce no se muestra, como un tipo desconocido: no se inventa si se puede responder.
                val state = InvitationState.entries.firstOrNull { it.name == detail.status } ?: return Mapped.Skipped
                val received = ReceivedInvitation(detail.id, family.id, family.name, actorName, role, expires)
                Mapped.Item(InvitationReceivedNotification(id, created, isRead, received, state))
            }
            else -> Mapped.Item(
                InvitationRespondedNotification(id, created, isRead, family.id, family.name, actorName, accepted = type == ACCEPTED),
            )
        }
    }

    private fun instantOrNull(text: String): Instant? = try {
        Instant.parse(text)
    } catch (e: DateTimeParseException) {
        null
    }

    @Serializable
    private data class PageDto(val items: List<NotificationDto>, val total: Int)

    @Serializable
    private data class NotificationDto(
        val id: String,
        val type: String,
        val createdAt: String,
        val isRead: Boolean,
        val family: FamilyDto? = null,
        val actor: ActorDto? = null,
        val invitation: InvitationDto? = null,
    )

    @Serializable
    private data class FamilyDto(val id: String, val name: String)

    @Serializable
    private data class ActorDto(val displayName: String? = null)

    @Serializable
    private data class InvitationDto(val id: String, val role: String, val status: String, val expiresAt: String)

    @Serializable
    private data class ErrorDto(val error: String? = null)

    private companion object {
        const val RECEIVED = "INVITATION_RECEIVED"
        const val ACCEPTED = "INVITATION_ACCEPTED"
        const val DECLINED = "INVITATION_DECLINED"
        val KNOWN_TYPES = setOf(RECEIVED, ACCEPTED, DECLINED)
        const val PAGE_SIZE = 20
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val REQUEST_TIMEOUT_MS = 15_000L
    }
}
