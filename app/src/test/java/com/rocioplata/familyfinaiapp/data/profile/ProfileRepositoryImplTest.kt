package com.rocioplata.familyfinaiapp.data.profile

import com.rocioplata.familyfinaiapp.data.family.FakeConnectivity
import com.rocioplata.familyfinaiapp.data.family.FakeHeaderRepository
import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.profile.ProfileFailure
import com.rocioplata.familyfinaiapp.domain.profile.ProfileResult
import com.rocioplata.familyfinaiapp.domain.profile.UserProfile
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileRepositoryImplTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val requests = mutableListOf<HttpRequestData>()
    private val header = FakeHeaderRepository()
    private val connectivity = FakeConnectivity()

    private fun repository(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData = { error("no debe llamar al backend") },
    ): ProfileRepositoryImpl {
        val client = HttpClient(MockEngine { request -> requests += request; handler(request) }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            install(SessionAuth) { accessToken = { "tok" } }
        }
        return ProfileRepositoryImpl(ProfileRemoteDataSource(client, "http://localhost:3000"), header, connectivity)
    }

    private fun reply(status: HttpStatusCode, body: String = ""): suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData =
        { respond(body, status, jsonHeaders) }

    private val displayName: String? get() = header.data.value.displayName?.value

    @Test
    fun sinConexion_ningunaOperacionLlamaAlBackend() = runTest {
        connectivity.online = false
        val repository = repository()

        assertEquals(ProfileResult.Failure(ProfileFailure.Offline), repository.load())
        assertEquals(ProfileResult.Failure(ProfileFailure.Offline), repository.updateDisplayName("Rocío"))
        assertEquals(ProfileResult.Failure(ProfileFailure.Offline), repository.changePassword("actual", "nueva-123"))
        assertTrue(requests.isEmpty())
        assertNull(displayName)
    }

    @Test
    fun load_conExito_devuelveElPerfilYFijaElNombreEnLaCabecera() = runTest {
        val repository = repository(reply(HttpStatusCode.OK, """{"email":"rocio@example.com","displayName":"Rocío"}"""))

        val result = repository.load()

        assertEquals(ProfileResult.Success(UserProfile("rocio@example.com", "Rocío")), result)
        assertEquals("Rocío", displayName)
    }

    @Test
    fun load_conFallo_noTocaLaCabecera() = runTest {
        val repository = repository(reply(HttpStatusCode.InternalServerError))

        assertEquals(ProfileResult.Failure(ProfileFailure.Unknown), repository.load())
        assertNull(displayName)
    }

    @Test
    fun updateDisplayName_conExito_fijaEnLaCabeceraElNombreQueGuardoElBackend() = runTest {
        val repository = repository(reply(HttpStatusCode.OK, """{"displayName":"Rocío Plata"}"""))

        val result = repository.updateDisplayName("Rocío Plata")

        assertEquals(ProfileResult.Success("Rocío Plata"), result)
        assertEquals("Rocío Plata", displayName)
        assertEquals(1, requests.size)
    }

    @Test
    fun updateDisplayName_rechazado_noTocaLaCabecera() = runTest {
        val repository = repository(reply(HttpStatusCode.BadRequest, """{"error":"IDENTITY.INVALID_DISPLAY_NAME"}"""))

        assertEquals(ProfileResult.Failure(ProfileFailure.InvalidDisplayName), repository.updateDisplayName("x"))
        assertNull(displayName)
    }

    @Test
    fun changePassword_conExito_noTocaLaCabecera() = runTest {
        val repository = repository(reply(HttpStatusCode.NoContent))

        assertEquals(ProfileResult.Success(Unit), repository.changePassword("actual", "nueva-123"))
        assertNull(displayName)
        assertEquals(1, requests.size)
    }

    @Test
    fun changePassword_contrasenaActualIncorrecta() = runTest {
        val repository = repository(reply(HttpStatusCode.Unauthorized, """{"error":"IDENTITY.INVALID_CREDENTIALS"}"""))

        assertEquals(ProfileResult.Failure(ProfileFailure.WrongCurrentPassword), repository.changePassword("mala", "nueva-123"))
    }
}
