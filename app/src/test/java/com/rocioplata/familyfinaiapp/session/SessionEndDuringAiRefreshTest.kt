package com.rocioplata.familyfinaiapp.session

import com.rocioplata.familyfinaiapp.data.ai.AiSuggestionsRemoteDataSource
import com.rocioplata.familyfinaiapp.data.ai.AiSuggestionsRepositoryImpl
import com.rocioplata.familyfinaiapp.data.auth.AuthRemoteDataSource
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.data.session.SessionStore
import com.rocioplata.familyfinaiapp.data.session.StoredSession
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.auth.SessionEndReason
import com.rocioplata.familyfinaiapp.domain.auth.SessionState
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.ui.movements.FakeMovements
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Cableado real de sesión, plugin y repositorio de sugerencias. Equivalente de [SessionEndDuringHeaderRefreshTest]:
 * una recarga recibe 401, la renovación es rechazada y el cierre de sesión debe completarse (y olvidar cuota y
 * pendientes) aunque esa recarga siga esperando.
 */
class SessionEndDuringAiRefreshTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

    private class FakeStore(var stored: StoredSession?) : SessionStore {
        override suspend fun read() = stored
        override suspend fun save(session: StoredSession) {
            stored = session
        }

        override suspend fun clear() {
            stored = null
        }
    }

    private object Online : ConnectivityObserver {
        override val isOnline: Flow<Boolean> = flowOf(true)
    }

    @Test
    fun renovacionRechazadaDuranteLaRecarga_cierraLaSesionYOlvidaLasPendientes() = runTest {
        var tokenRejected = false
        val engine = MockEngine { request ->
            when {
                request.url.encodedPath == "/auth/refresh" ->
                    respond("""{"error":"AUTH.INVALID_REFRESH_TOKEN"}""", HttpStatusCode.Unauthorized, jsonHeaders)
                tokenRejected ->
                    respond("""{"error":"AUTH.INVALID_TOKEN"}""", HttpStatusCode.Unauthorized, jsonHeaders)
                else -> respond(
                    """[{"id":"s-1","source":"TEXT","type":"EXPENSE","amount":{"amount":1000,"currency":"CLP"},""" +
                        """"categoryId":null,"tagId":null,"occurredOn":"2026-12-08T15:00:00.000Z","title":null,""" +
                        """"confidence":0.5,"expiresAt":"2026-12-09T15:00:00.000Z","rawInput":"1000"}]""",
                    HttpStatusCode.OK,
                    jsonHeaders,
                )
            }
        }
        val json = Json { ignoreUnknownKeys = true }
        val publicClient = HttpClient(engine) { install(ContentNegotiation) { json(json) } }
        lateinit var manager: SessionManager
        val apiClient = HttpClient(engine) {
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout)
            install(SessionAuth) {
                accessToken = { manager.accessToken() }
                refresh = { manager.refreshAfter(it) }
            }
        }
        val repository by lazy {
            AiSuggestionsRepositoryImpl(
                AiSuggestionsRemoteDataSource(apiClient, "http://localhost", MovementDates()),
                FakeMovements(),
                manager,
                Online,
            )
        }
        val store = FakeStore(StoredSession("u-1", "acc-1", "ref-1"))
        manager = SessionManager(
            store,
            AuthRemoteDataSource(publicClient, apiClient, "http://localhost"),
        ) { repository.clear() }
        manager.load()
        repository.refreshPending("f-1")
        assertEquals(listOf("s-1"), repository.pending("f-1").first()?.map { it.id })
        tokenRejected = true

        // El límite usa tiempo real (ver el test de cabecera): el MockEngine responde en otro hilo.
        val result = withContext(Dispatchers.Default.limitedParallelism(1)) {
            withTimeout(5_000) { repository.refreshPending("f-1") }
        }

        assertEquals(AiSuggestionResult.Failure(AiSuggestionFailure.Unauthorized), result)
        assertEquals(SessionState.SignedOut(SessionEndReason.Expired), manager.state.value)
        assertNull(store.stored)
        assertNull(repository.pending("f-1").first())
    }
}
