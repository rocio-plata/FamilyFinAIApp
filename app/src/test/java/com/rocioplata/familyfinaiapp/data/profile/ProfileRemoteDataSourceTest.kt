package com.rocioplata.familyfinaiapp.data.profile

import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.profile.ProfileFailure
import com.rocioplata.familyfinaiapp.domain.profile.ProfileResult
import com.rocioplata.familyfinaiapp.domain.profile.UserProfile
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
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException

class ProfileRemoteDataSourceTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<HttpRequestData>()

    private fun source(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): ProfileRemoteDataSource {
        val client = HttpClient(MockEngine { request -> requests += request; handler(request) }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            install(SessionAuth) { accessToken = { "tok" } }
        }
        return ProfileRemoteDataSource(client, "http://localhost:3000/")
    }

    private fun reply(status: HttpStatusCode, body: String = ""): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData =
        { respond(body, status, jsonHeaders) }

    private fun errorBody(code: String) = """{"error":"$code","message":"texto que no se lee"}"""

    private fun <T> ProfileResult<T>.failure(): ProfileFailure = (this as ProfileResult.Failure).failure

    private fun <T> ProfileResult<T>.value(): T = (this as ProfileResult.Success).value

    private fun HttpRequestData.json(): JsonObject = Json.parseToJsonElement((body as TextContent).text) as JsonObject

    // --- GET /me/profile ---

    @Test
    fun profile_leeCorreoYNombre_eIgnoraLosDemasCampos() = runTest {
        val body = """{"userId":"u-1","email":"rocio@example.com","displayName":"Rocío","createdAt":"2026-03-01T10:00:00.000Z","otro":1}"""
        val source = source(reply(HttpStatusCode.OK, body))

        val result = source.profile()

        assertEquals(UserProfile("rocio@example.com", "Rocío"), result.value())
        assertEquals(HttpMethod.Get, requests.single().method)
        assertEquals("/me/profile", requests.single().url.encodedPath)
        assertEquals("Bearer tok", requests.single().headers[HttpHeaders.Authorization])
    }

    @Test
    fun profile_sinCorreoEnLaRespuesta_esErrorGenerico() = runTest {
        val source = source(reply(HttpStatusCode.OK, """{"displayName":"Rocío"}"""))

        assertEquals(ProfileFailure.Unknown, source.profile().failure())
    }

    @Test
    fun profile_usuarioInexistente_esErrorGenerico() = runTest {
        val source = source(reply(HttpStatusCode.NotFound, errorBody("IDENTITY.USER_NOT_FOUND")))

        assertEquals(ProfileFailure.Unknown, source.profile().failure())
    }

    // --- PATCH /me/display-name ---

    @Test
    fun updateDisplayName_enviaElNombreYDevuelveElDelBackend() = runTest {
        val source = source(reply(HttpStatusCode.OK, """{"displayName":"Rocío Plata"}"""))

        val result = source.updateDisplayName("Rocío Plata ")

        assertEquals("Rocío Plata", result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Patch, request.method)
        assertEquals("/me/display-name", request.url.encodedPath)
        // El repositorio recorta; el remoto envía lo que recibe.
        assertEquals(JsonObject(mapOf("displayName" to JsonPrimitive("Rocío Plata "))), request.json())
    }

    @Test
    fun updateDisplayName_nombreInvalido() = runTest {
        val source = source(reply(HttpStatusCode.BadRequest, errorBody("IDENTITY.INVALID_DISPLAY_NAME")))

        assertEquals(ProfileFailure.InvalidDisplayName, source.updateDisplayName("x").failure())
    }

    // --- PATCH /me/password ---

    @Test
    fun changePassword_enviaLasContrasenasSinRecortar_y204EsExito() = runTest {
        val source = source(reply(HttpStatusCode.NoContent))

        val result = source.changePassword(" actual ", " nueva-123 ")

        assertEquals(Unit, result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Patch, request.method)
        assertEquals("/me/password", request.url.encodedPath)
        assertEquals(
            JsonObject(mapOf("currentPassword" to JsonPrimitive(" actual "), "newPassword" to JsonPrimitive(" nueva-123 "))),
            request.json(),
        )
    }

    @Test
    fun changePassword_contrasenaActualIncorrecta_unaSolaPeticion() = runTest {
        val source = source(reply(HttpStatusCode.Unauthorized, errorBody("IDENTITY.INVALID_CREDENTIALS")))

        val result = source.changePassword("mala", "nueva-123")

        assertEquals(ProfileFailure.WrongCurrentPassword, result.failure())
        assertEquals(1, requests.size)
    }

    @Test
    fun changePassword_contrasenaDebil() = runTest {
        val source = source(reply(HttpStatusCode.BadRequest, errorBody("IDENTITY.WEAK_PASSWORD")))

        assertEquals(ProfileFailure.WeakPassword, source.changePassword("actual", "corta").failure())
    }

    @Test
    fun changePassword_unRespuesta200EnVezDe204_esErrorGenerico() = runTest {
        val source = source(reply(HttpStatusCode.OK, "{}"))

        assertEquals(ProfileFailure.Unknown, source.changePassword("actual", "nueva-123").failure())
    }

    @Test
    fun passwordRequest_toStringNoMuestraLasContrasenas() {
        val text = ProfileRemoteDataSource.PasswordRequest("secreto-actual", "secreto-nuevo").toString()

        assertFalse(text.contains("secreto"))
    }

    // --- Comunes ---

    @Test
    fun errorDelServidorSinCodigo_esErrorGenerico() = runTest {
        val source = source(reply(HttpStatusCode.InternalServerError, "no es json"))

        assertEquals(ProfileFailure.Unknown, source.profile().failure())
        assertEquals(ProfileFailure.Unknown, source.updateDisplayName("x").failure())
        assertEquals(ProfileFailure.Unknown, source.changePassword("a", "b").failure())
    }

    @Test
    fun sinRed_esErrorDeRed() = runTest {
        val source = source { throw IOException("sin red") }

        assertEquals(ProfileFailure.Network, source.profile().failure())
        assertEquals(ProfileFailure.Network, source.updateDisplayName("x").failure())
        assertEquals(ProfileFailure.Network, source.changePassword("a", "b").failure())
    }

    @Test
    fun esperaExcesiva_esErrorGenericoYNoDeRed() = runTest {
        val source = source { request -> throw HttpRequestTimeoutException(request.url.toString(), 15_000L) }

        assertEquals(ProfileFailure.Unknown, source.profile().failure())
        assertEquals(ProfileFailure.Unknown, source.updateDisplayName("x").failure())
        assertEquals(ProfileFailure.Unknown, source.changePassword("a", "b").failure())
    }

    @Test
    fun cancelacion_seRelanza() {
        val source = source { throw CancellationException("cancelada") }

        assertThrows(CancellationException::class.java) { runBlocking { source.profile() } }
        assertThrows(CancellationException::class.java) { runBlocking { source.updateDisplayName("x") } }
        assertThrows(CancellationException::class.java) { runBlocking { source.changePassword("a", "b") } }
    }
}
