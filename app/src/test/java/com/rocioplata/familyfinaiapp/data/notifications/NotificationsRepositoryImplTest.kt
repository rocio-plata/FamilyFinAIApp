package com.rocioplata.familyfinaiapp.data.notifications

import com.rocioplata.familyfinaiapp.data.family.FakeConnectivity
import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsResult
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationsRepositoryImplTest {
    private val requests = mutableListOf<Pair<HttpMethod, String>>()
    private val connectivity = FakeConnectivity()
    private var status = HttpStatusCode.OK
    private var body = """{"items":[],"total":0,"limit":20,"offset":0}"""

    private val repository = NotificationsRepositoryImpl(
        NotificationsRemoteDataSource(
            HttpClient(
                MockEngine {
                    requests += it.method to it.url.encodedPath
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ) {
                install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
                install(HttpTimeout)
                install(SessionAuth) { accessToken = { "tok" } }
            },
            "http://x",
        ),
        connectivity,
    )

    @Test
    fun sinConexion_lasTresOperacionesDevuelvenOfflineSinLlamarAlBackend() = runTest {
        connectivity.online = false

        val results = listOf(repository.list(0), repository.markRead("n-1"), repository.markAllRead())

        for (result in results) {
            assertEquals(NotificationsFailure.Offline, (result as NotificationsResult.Failure).failure)
        }
        assertTrue(requests.isEmpty())
    }

    @Test
    fun conConexion_llamaAlBackendYDevuelveSuResultado() = runTest {
        val list = repository.list(20)
        status = HttpStatusCode.NoContent
        val read = repository.markRead("n-1")
        val all = repository.markAllRead()

        assertTrue(list is NotificationsResult.Success)
        assertTrue(read is NotificationsResult.Success)
        assertTrue(all is NotificationsResult.Success)
        assertEquals(
            listOf(
                HttpMethod.Get to "/me/notifications",
                HttpMethod.Post to "/me/notifications/n-1/read",
                HttpMethod.Post to "/me/notifications/read-all",
            ),
            requests,
        )
    }

    @Test
    fun conConexion_unFalloDelBackendSePropagaTipado() = runTest {
        status = HttpStatusCode.Unauthorized
        body = ""

        assertEquals(NotificationsFailure.Unauthorized, (repository.markAllRead() as NotificationsResult.Failure).failure)
    }
}
