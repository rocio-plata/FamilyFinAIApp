package com.rocioplata.familyfinaiapp.data.assistant

import com.rocioplata.familyfinaiapp.data.ai.AiSuggestionsRemoteDataSource
import com.rocioplata.familyfinaiapp.data.ai.AiSuggestionsRepositoryImpl
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.session.Session
import com.rocioplata.familyfinaiapp.session.SessionProvider
import com.rocioplata.familyfinaiapp.ui.movements.FakeMovements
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** El repositorio del Asistente con la cuota real de la IA, sobre un backend simulado (T-07 de la 018). */
class AssistantRepositoryImplTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val today = LocalDate.of(2026, 12, 12)
    private val knownUsage = """{"limit":30,"used":4,"remaining":26,"resetsAt":"2026-12-13T03:00:00.000Z"}"""

    private class Connectivity(var online: Boolean = true) : ConnectivityObserver {
        override val isOnline: Flow<Boolean> get() = flowOf(online)
    }

    private class Env(
        val assistant: AssistantRepositoryImpl,
        val ai: AiSuggestionsRepositoryImpl,
        val requests: MutableList<Pair<HttpMethod, String>>,
        val connectivity: Connectivity,
    ) {
        var answer: Pair<HttpStatusCode, String> = HttpStatusCode.OK to ""
        var gate: CompletableDeferred<Unit>? = null
    }

    private fun env(): Env {
        val requests = mutableListOf<Pair<HttpMethod, String>>()
        lateinit var env: Env
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            requests += request.method to path
            if (path.endsWith("/ai-usage")) {
                respond(knownUsage, HttpStatusCode.OK, jsonHeaders)
            } else {
                env.gate?.await()
                respond(env.answer.second, env.answer.first, jsonHeaders)
            }
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
        }
        val dates = MovementDates(Clock.fixed(Instant.parse("2026-12-12T15:00:00Z"), ZoneOffset.UTC))
        val connectivity = Connectivity()
        val session = object : SessionProvider {
            override suspend fun current() = Session("u-1", "tok")
        }
        val ai = AiSuggestionsRepositoryImpl(
            AiSuggestionsRemoteDataSource(client, "http://x", dates),
            FakeMovements(),
            session,
            connectivity,
        )
        val assistant = AssistantRepositoryImpl(AssistantRemoteDataSource(client, "http://x"), ai, connectivity)
        env = Env(assistant, ai, requests, connectivity)
        return env
    }

    private suspend fun Env.ask() = assistant.ask("f-1", "¿Cuánto gastamos?", today, emptyList())

    private fun answered(used: Int, remaining: Int) = HttpStatusCode.OK to
        """{"answer":"Llevan gastos.","facts":[],""" +
        """"usage":{"limit":30,"used":$used,"remaining":$remaining,"resetsAt":"2026-12-13T03:00:00.000Z"}}"""

    @Test
    fun sinConexion_noLlama() = runTest {
        val env = env()
        env.connectivity.online = false

        assertEquals(AssistantResult.Failure(AssistantFailure.Offline), env.ask())
        assertEquals(emptyList<Pair<HttpMethod, String>>(), env.requests)
    }

    @Test
    fun respuesta_actualizaLaCuotaCompartida() = runTest {
        val env = env()
        env.answer = answered(used = 8, remaining = 22)

        val result = env.ask()

        assertTrue(result is AssistantResult.Success)
        assertEquals(AiUsage(30, 8, 22, Instant.parse("2026-12-13T03:00:00Z")), env.ai.usage.first())
        assertEquals(listOf(HttpMethod.Post to "/families/f-1/assistant/questions"), env.requests)
    }

    @Test
    fun cuotaAgotada_laDejaEnCeroConLaHoraDeRenovacion() = runTest {
        val env = env()
        env.ai.refreshUsage("f-1")
        env.answer = HttpStatusCode.TooManyRequests to
            """{"error":"AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED","details":{"resetsAt":"2026-12-13T04:00:00.000Z"}}"""

        env.ask()

        assertEquals(AiUsage(30, 30, 0, Instant.parse("2026-12-13T04:00:00Z")), env.ai.usage.first())
    }

    @Test
    fun servicioNoDisponible_noTocaLaCuota() = runTest {
        val env = env()
        env.ai.refreshUsage("f-1")
        val before = env.ai.usage.first()
        env.answer = HttpStatusCode.ServiceUnavailable to """{"error":"AI_ASSISTANCE.PROVIDER_UNAVAILABLE"}"""

        assertEquals(AssistantResult.Failure(AssistantFailure.ProviderUnavailable), env.ask())
        assertEquals(before, env.ai.usage.first())
    }

    @Test
    fun respuestaQueLlegaTrasTerminarLaSesion_noFijaLaCuota() = runTest {
        val env = env()
        env.answer = answered(used = 8, remaining = 22)
        env.gate = CompletableDeferred()

        val pending = async { env.ask() }
        yield()
        env.ai.clear()
        env.gate?.complete(Unit)
        pending.await()

        assertNull(env.ai.usage.first())
    }
}
