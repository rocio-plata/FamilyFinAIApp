package com.rocioplata.familyfinaiapp.data.notifications

import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.family.ReceivedInvitation
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationReceivedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationRespondedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsPage
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Instant

class NotificationsRemoteDataSourceTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val created = "2026-12-01T14:30:00.000Z"
    private val expires = "2026-12-08T14:30:00.000Z"

    private fun source(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): NotificationsRemoteDataSource {
        val client = HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            install(SessionAuth) { accessToken = { "tok" } }
        }
        return NotificationsRemoteDataSource(client, "http://localhost:3000")
    }

    private fun reply(status: HttpStatusCode, body: String = ""): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData =
        { respond(body, status, jsonHeaders) }

    private fun errorBody(code: String) = """{"error":"$code","message":"texto que no se lee"}"""

    private fun <T> NotificationsResult<T>.value(): T = (this as NotificationsResult.Success).value

    private fun <T> NotificationsResult<T>.failure(): NotificationsFailure = (this as NotificationsResult.Failure).failure

    private fun page(vararg items: String, total: Int = items.size) =
        """{"items":[${items.joinToString(",")}],"total":$total,"limit":20,"offset":0}"""

    private fun received(
        id: String = "i-1",
        isRead: Boolean = false,
        actor: String = """{"displayName":"Rocío"}""",
        status: String = "PENDING",
        role: String = "MEMBER",
    ) = """{"id":"$id","type":"INVITATION_RECEIVED","createdAt":"$created","isRead":$isRead,""" +
        """"family":{"id":"f-9","name":"Familia Gómez"},"actor":$actor,""" +
        """"invitation":{"id":"$id","role":"$role","status":"$status","expiresAt":"$expires"}}"""

    private fun responded(id: String, type: String, isRead: Boolean = false, actor: String = """{"displayName":"Persona"}""") =
        """{"id":"$id","type":"$type","createdAt":"$created","isRead":$isRead,"family":{"id":"f-9","name":"Familia Gómez"},"actor":$actor}"""

    private class Captured(
        var method: HttpMethod? = null,
        var path: String? = null,
        var query: Map<String, String> = emptyMap(),
        var auth: String? = null,
        var hadBody: Boolean = false,
        var contentType: String? = null,
    )

    private suspend fun capture(status: HttpStatusCode, body: String = "", call: suspend (NotificationsRemoteDataSource) -> Any?): Captured {
        val seen = Captured()
        val source = source {
            seen.method = it.method
            seen.path = it.url.encodedPath
            seen.query = it.url.parameters.entries().associate { (k, v) -> k to v.first() }
            seen.auth = it.headers[HttpHeaders.Authorization]
            seen.hadBody = it.body is TextContent
            seen.contentType = it.body.contentType?.toString()
            respond(body, status, jsonHeaders)
        }
        call(source)
        return seen
    }

    // --- Listar ---

    @Test
    fun listar_envia_GET_con_limit_20_el_offset_y_el_Bearer() = runTest {
        val seen = capture(HttpStatusCode.OK, page()) { it.list(offset = 40) }

        assertEquals(HttpMethod.Get, seen.method)
        assertEquals("/me/notifications", seen.path)
        assertEquals(mapOf("limit" to "20", "offset" to "40"), seen.query)
        assertEquals("Bearer tok", seen.auth)
    }

    @Test
    fun listar_mapeaLaInvitacionRecibidaConSuEstado() = runTest {
        val result = source(reply(HttpStatusCode.OK, page(received("i-1")))).list(0)

        val item = result.value().items.single() as InvitationReceivedNotification
        assertEquals("i-1", item.id)
        assertEquals(Instant.parse(created), item.createdAt)
        assertFalse(item.isRead)
        assertEquals(InvitationState.PENDING, item.state)
        assertEquals(
            ReceivedInvitation("i-1", "f-9", "Familia Gómez", "Rocío", FamilyRole.MEMBER, Instant.parse(expires)),
            item.invitation,
        )
    }

    @Test
    fun listar_mapeaCadaEstadoDeLaInvitacion() = runTest {
        val body = page(
            received("a", status = "PENDING"), received("b", status = "ACCEPTED"), received("c", status = "DECLINED"),
            received("d", status = "REVOKED"), received("e", status = "EXPIRED"),
        )

        val states = source(reply(HttpStatusCode.OK, body)).list(0).value().items
            .map { (it as InvitationReceivedNotification).state }

        assertEquals(
            listOf(InvitationState.PENDING, InvitationState.ACCEPTED, InvitationState.DECLINED, InvitationState.REVOKED, InvitationState.EXPIRED),
            states,
        )
    }

    @Test
    fun listar_mapeaLasRespuestasAceptadaYRechazada() = runTest {
        val body = page(responded("r-1", "INVITATION_ACCEPTED"), responded("r-2", "INVITATION_DECLINED", isRead = true))

        val items = source(reply(HttpStatusCode.OK, body)).list(0).value().items

        assertEquals(
            InvitationRespondedNotification("r-1", Instant.parse(created), false, "f-9", "Familia Gómez", "Persona", accepted = true),
            items[0],
        )
        assertEquals(
            InvitationRespondedNotification("r-2", Instant.parse(created), true, "f-9", "Familia Gómez", "Persona", accepted = false),
            items[1],
        )
    }

    @Test
    fun listar_conservaElOrdenDelBackend() = runTest {
        val body = page(received("i-2"), responded("r-1", "INVITATION_ACCEPTED"), received("i-3"))

        assertEquals(listOf("i-2", "r-1", "i-3"), source(reply(HttpStatusCode.OK, body)).list(0).value().items.map { it.id })
    }

    @Test
    fun listar_elNombreNuloOAusenteSeAceptaComoDesconocido() = runTest {
        val body = page(
            received("i-1", actor = """{"displayName":null}"""),
            responded("r-1", "INVITATION_ACCEPTED", actor = """{"displayName":null}"""),
        )

        val items = source(reply(HttpStatusCode.OK, body)).list(0).value().items

        assertNull((items[0] as InvitationReceivedNotification).invitation.invitedByName)
        assertNull((items[1] as InvitationRespondedNotification).responderName)
    }

    @Test
    fun listar_ignoraUnTipoDesconocidoAunqueNoTraigaFamiliaNiActor() = runTest {
        val unknown = """{"id":"x-1","type":"BUDGET_EXCEEDED","createdAt":"$created","isRead":false}"""

        val result = source(reply(HttpStatusCode.OK, page(unknown, received("i-1"), total = 2))).list(0)

        assertEquals(listOf("i-1"), result.value().items.map { it.id })
    }

    @Test
    fun listar_ignoraUnaInvitacionConUnEstadoQueLaAppNoConoce() = runTest {
        val result = source(reply(HttpStatusCode.OK, page(received("i-1", status = "SUSPENDED"), received("i-2")))).list(0)

        assertEquals(listOf("i-2"), result.value().items.map { it.id })
    }

    @Test
    fun listar_unaNotificacionConocidaMalformadaDevuelveInvalidData() = runTest {
        val noInvitation = """{"id":"i-1","type":"INVITATION_RECEIVED","createdAt":"$created","isRead":false,"family":{"id":"f","name":"F"},"actor":{"displayName":null}}"""
        val noFamily = """{"id":"r-1","type":"INVITATION_ACCEPTED","createdAt":"$created","isRead":false,"actor":{"displayName":null}}"""
        val badDate = responded("r-2", "INVITATION_DECLINED").replace(created, "ayer")
        val badRole = received("i-2", role = "ADMIN")

        for (item in listOf(noInvitation, noFamily, badDate, badRole)) {
            val result = source(reply(HttpStatusCode.OK, page(item))).list(0)
            assertEquals(item, NotificationsFailure.InvalidData, result.failure())
        }
    }

    @Test
    fun listar_unCuerpoQueNoEsUnaPaginaDevuelveInvalidData() = runTest {
        assertEquals(NotificationsFailure.InvalidData, source(reply(HttpStatusCode.OK, """{"algo":1}""")).list(0).failure())
        assertEquals(NotificationsFailure.InvalidData, source(reply(HttpStatusCode.OK, "no es json")).list(0).failure())
    }

    // --- Paginación ---

    @Test
    fun listar_haySiguientePaginaMientrasElOffsetNoAlcanceElTotal() = runTest {
        val first = source(reply(HttpStatusCode.OK, page(received("a"), received("b"), total = 5))).list(offset = 0)
        val last = source(reply(HttpStatusCode.OK, page(received("e"), total = 5))).list(offset = 4)

        assertEquals(2, first.value().nextOffset)
        assertNull(last.value().nextOffset)
    }

    @Test
    fun listar_laSiguientePaginaCuentaLoQueMandoElBackendNoLoQueSeMuestra() = runTest {
        val unknown = """{"id":"x-1","type":"OTRO","createdAt":"$created","isRead":false}"""

        val result = source(reply(HttpStatusCode.OK, page(unknown, unknown, received("a"), total = 10))).list(offset = 0)

        assertEquals(1, result.value().items.size)
        assertEquals(3, result.value().nextOffset)
    }

    @Test
    fun listar_unaPaginaVaciaNuncaTieneSiguienteAunqueElTotalLoDiga() = runTest {
        val result = source(reply(HttpStatusCode.OK, page(total = 7))).list(offset = 20)

        assertEquals(NotificationsPage(emptyList(), nextOffset = null), result.value())
    }

    // --- Marcar como leída ---

    @Test
    fun marcarLeida_envia_POST_sinCuerpoNiContentType() = runTest {
        val seen = capture(HttpStatusCode.NoContent) { it.markRead("n-1") }

        assertEquals(HttpMethod.Post, seen.method)
        assertEquals("/me/notifications/n-1/read", seen.path)
        assertEquals("Bearer tok", seen.auth)
        assertFalse(seen.hadBody)
        assertNull(seen.contentType)
    }

    @Test
    fun marcarTodas_envia_POST_read_all_sinCuerpo() = runTest {
        val seen = capture(HttpStatusCode.NoContent) { it.markAllRead() }

        assertEquals(HttpMethod.Post, seen.method)
        assertEquals("/me/notifications/read-all", seen.path)
        assertFalse(seen.hadBody)
    }

    @Test
    fun marcarLeida_204esExito() = runTest {
        assertTrue(source(reply(HttpStatusCode.NoContent)).markRead("n-1") is NotificationsResult.Success)
        assertTrue(source(reply(HttpStatusCode.NoContent)).markAllRead() is NotificationsResult.Success)
    }

    // --- Errores ---

    @Test
    fun errores_deNotificacionInexistenteEIdInvalido() = runTest {
        val notFound = source(reply(HttpStatusCode.NotFound, errorBody("FAMILY_ACCESS.NOTIFICATION_NOT_FOUND"))).markRead("n-1")
        val invalidId = source(reply(HttpStatusCode.BadRequest, errorBody("FAMILY_ACCESS.INVALID_NOTIFICATION_ID"))).markRead("x")

        assertEquals(NotificationsFailure.NotFound, notFound.failure())
        assertEquals(NotificationsFailure.InvalidData, invalidId.failure())
    }

    @Test
    fun errores_401esNoAutorizadoYOtrosSonDesconocidos() = runTest {
        assertEquals(NotificationsFailure.Unauthorized, source(reply(HttpStatusCode.Unauthorized, errorBody("AUTH.INVALID_TOKEN"))).list(0).failure())
        assertEquals(NotificationsFailure.Unknown, source(reply(HttpStatusCode.InternalServerError)).list(0).failure())
        assertEquals(NotificationsFailure.Unknown, source(reply(HttpStatusCode.BadRequest, errorBody("HTTP.INVALID_REQUEST_BODY"))).list(0).failure())
    }

    @Test
    fun errores_unaExcepcionDeRedEsNetwork() = runTest {
        val result = source { throw IOException("sin red") }.list(0)

        assertEquals(NotificationsFailure.Network, result.failure())
    }

    @Test
    fun cancelacion_seRelanza() {
        val source = source { throw CancellationException("cancelada") }

        assertThrows(CancellationException::class.java) { runBlocking { source.list(0) } }
        assertThrows(CancellationException::class.java) { runBlocking { source.markRead("n-1") } }
    }

    @Test
    fun toString_deLosModelosNoIncluyeNombres() = runTest {
        val items = source(reply(HttpStatusCode.OK, page(received("i-1"), responded("r-1", "INVITATION_ACCEPTED")))).list(0).value().items

        for (item in items) {
            assertFalse(item.toString(), item.toString().contains("Rocío") || item.toString().contains("Persona") || item.toString().contains("Gómez"))
        }
    }
}
