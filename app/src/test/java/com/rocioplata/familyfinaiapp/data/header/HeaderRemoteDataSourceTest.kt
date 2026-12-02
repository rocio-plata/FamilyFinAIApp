package com.rocioplata.familyfinaiapp.data.header

import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.header.HeaderFailure
import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

class HeaderRemoteDataSourceTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private fun source(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData): HeaderRemoteDataSource {
        val client = HttpClient(MockEngine(handler)) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            // El Bearer lo añade el cliente autenticado, no el data source.
            install(SessionAuth) { accessToken = { "tok" } }
        }
        return HeaderRemoteDataSource(client, "http://localhost:3000")
    }

    private fun reply(status: HttpStatusCode, body: String): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData =
        { respond(body, status, jsonHeaders) }

    @Test
    fun familias_exito_mapeaYEnviaBearer() = runTest {
        var auth: String? = null
        var path: String? = null
        val source = source {
            auth = it.headers[HttpHeaders.Authorization]
            path = it.url.encodedPath
            respond(
                """[{"familyId":"f-1","name":"Plata","role":"OWNER","defaultCurrency":"CLP","memberCount":3},
                    {"familyId":"f-2","name":"Depto","role":"MEMBER","defaultCurrency":"CLP","memberCount":2}]""",
                HttpStatusCode.OK,
                jsonHeaders,
            )
        }

        val result = source.families()

        assertEquals(
            RemoteResult.Success(
                listOf(
                    Family("f-1", "Plata", FamilyRole.OWNER, "CLP", memberCount = 3),
                    Family("f-2", "Depto", FamilyRole.MEMBER, "CLP", memberCount = 2),
                ),
            ),
            result,
        )
        assertEquals("Bearer tok", auth)
        assertEquals("/me/families", path)
    }

    @Test
    fun familias_laMonedaSeLeeDeCadaFamilia() = runTest {
        val source = source(
            reply(
                HttpStatusCode.OK,
                """[{"familyId":"f-1","name":"Plata","role":"OWNER","defaultCurrency":"USD"},
                    {"familyId":"f-2","name":"Depto","role":"MEMBER","defaultCurrency":"EUR"}]""",
            ),
        )

        val result = source.families() as RemoteResult.Success

        assertEquals(listOf("USD", "EUR"), result.value.map { it.currency })
    }

    @Test
    fun familias_sinMoneda_oConMonedaDesconocida_quedaSinMoneda() = runTest {
        val source = source(
            reply(
                HttpStatusCode.OK,
                """[{"familyId":"f-1","name":"Plata","role":"OWNER"},
                    {"familyId":"f-2","name":"Depto","role":"MEMBER","defaultCurrency":"ZZZZ"},
                    {"familyId":"f-3","name":"Otra","role":"MEMBER","defaultCurrency":null}]""",
            ),
        )

        val result = source.families() as RemoteResult.Success

        assertEquals(listOf(null, null, null), result.value.map { it.currency })
        assertEquals(listOf("Plata", "Depto", "Otra"), result.value.map { it.name })
    }

    @Test
    fun familias_sinNumeroDeMiembros_quedaNulo() = runTest {
        val source = source(
            reply(
                HttpStatusCode.OK,
                """[{"familyId":"f-1","name":"Plata","role":"OWNER"},
                    {"familyId":"f-2","name":"Depto","role":"MEMBER","memberCount":null}]""",
            ),
        )

        val result = source.families() as RemoteResult.Success

        assertEquals(listOf(null, null), result.value.map { it.memberCount })
    }

    @Test
    fun noLeidas_exito_devuelveElContador() = runTest {
        val source = source(reply(HttpStatusCode.OK, """{"count":2}"""))

        assertEquals(RemoteResult.Success(2), source.unreadNotifications())
    }

    @Test
    fun noLeidas_pideElContadorDeNotificaciones() = runTest {
        var path: String? = null
        val source = source { path = it.url.encodedPath; respond("""{"count":0}""", HttpStatusCode.OK, jsonHeaders) }

        source.unreadNotifications()

        assertEquals("/me/notifications/unread-count", path)
    }

    @Test
    fun noLeidas_cuerpoSinContador_esDatosInvalidos() = runTest {
        val source = source(reply(HttpStatusCode.OK, """{"total":3}"""))

        assertEquals(RemoteResult.Failure(HeaderFailure.InvalidData), source.unreadNotifications())
    }

    @Test
    fun perfil_exito_devuelveElNombre() = runTest {
        val source = source(reply(HttpStatusCode.OK, """{"userId":"u-1","email":"a@b.c","displayName":"rocío","createdAt":"x"}"""))

        assertEquals(RemoteResult.Success("rocío"), source.displayName())
    }

    @Test
    fun rolDesconocido_esErrorDeDatos() = runTest {
        val source = source(reply(HttpStatusCode.OK, """[{"familyId":"f","name":"N","role":"ADMIN"}]"""))

        assertEquals(RemoteResult.Failure(HeaderFailure.InvalidData), source.families())
    }

    @Test
    fun cuerpoMalformado_esErrorDeDatos() = runTest {
        val source = source(reply(HttpStatusCode.OK, """{"no":"es una lista"}"""))

        assertEquals(RemoteResult.Failure(HeaderFailure.InvalidData), source.families())
    }

    @Test
    fun errorHttp403ConRolInsuficiente_seIdentifica() = runTest {
        val source = source(reply(HttpStatusCode.Forbidden, """{"error":"FAMILY.INSUFFICIENT_ROLE","message":"secreto","details":null}"""))

        assertEquals(RemoteResult.Failure(HeaderFailure.InsufficientRole), source.families())
    }

    @Test
    fun error401_esNoAutorizado() = runTest {
        val source = source(reply(HttpStatusCode.Unauthorized, """{"error":"AUTH.INVALID_TOKEN","message":"x","details":null}"""))

        assertEquals(RemoteResult.Failure(HeaderFailure.Unauthorized), source.unreadNotifications())
    }

    @Test
    fun error500_esDesconocido() = runTest {
        val source = source(reply(HttpStatusCode.InternalServerError, "boom"))

        assertEquals(RemoteResult.Failure(HeaderFailure.Unknown), source.displayName())
    }

    @Test
    fun timeout_esErrorDeRed() = runTest {
        val source = source { throw HttpRequestTimeoutException("http://localhost:3000/me/families", 15_000L) }

        assertEquals(RemoteResult.Failure(HeaderFailure.Network), source.families())
    }

    @Test
    fun sinConexion_esErrorDeRed() = runTest {
        val source = source { throw IOException("sin red") }

        assertEquals(RemoteResult.Failure(HeaderFailure.Network), source.unreadNotifications())
    }
}
