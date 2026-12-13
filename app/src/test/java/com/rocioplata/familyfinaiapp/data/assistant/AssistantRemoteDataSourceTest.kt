package com.rocioplata.familyfinaiapp.data.assistant

import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFact
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantRole
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantTurn
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.session.RefreshOutcome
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
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

class AssistantRemoteDataSourceTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val today = LocalDate.of(2026, 12, 12)
    private val requests = mutableListOf<HttpRequestData>()
    private val usageJson = """{"limit":30,"used":7,"remaining":23,"resetsAt":"2026-12-13T03:00:00.000Z"}"""
    private val usage = AiUsage(30, 7, 23, Instant.parse("2026-12-13T03:00:00Z"))

    private fun source(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): AssistantRemoteDataSource {
        val client = HttpClient(MockEngine { requests += it; handler(it) }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            install(SessionAuth) { accessToken = { "tok" } }
        }
        return AssistantRemoteDataSource(client, "http://localhost:3000/")
    }

    private fun replying(status: HttpStatusCode, body: String = "") = source { respond(body, status, jsonHeaders) }

    private fun answerJson(facts: String = "[]", answer: String = "Este mes llevan gastos.") =
        """{"answer":"$answer","facts":$facts,"usage":$usageJson}"""

    private fun factJson(
        amount: String = """{"amount":286450,"currency":"CLP"}""",
        limit: String = "null",
        percentage: String = "null",
        from: String = "2026-10-01",
        type: String = "\"EXPENSE\"",
    ) = """{"label":"Gastos en Supermercado","amount":$amount,"limit":$limit,"percentage":$percentage,""" +
        """"from":"$from","to":"2026-12-12","type":$type,"categoryId":"c-1","tagId":null,""" +
        """"paymentMethodId":null,"memberId":"u-2"}"""

    private suspend fun ask(source: AssistantRemoteDataSource, history: List<AssistantTurn> = emptyList()) =
        source.ask("f-1", "¿Cuánto gastamos?", today, history)

    private fun body(request: HttpRequestData): JsonObject =
        Json.parseToJsonElement((request.body as TextContent).text).jsonObject

    private fun <T> AssistantResult<T>.value(): T = (this as AssistantResult.Success).value
    private fun AssistantResult<*>.failure(): AssistantFailure = (this as AssistantResult.Failure).failure

    @Test
    fun envia_rutaMetodoYCuerpoSinHistorial() = runTest {
        val source = replying(HttpStatusCode.OK, answerJson())

        ask(source)

        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("http://localhost:3000/families/f-1/assistant/questions", request.url.toString())
        val body = body(request)
        assertEquals("¿Cuánto gastamos?", body["question"].toString().trim('"'))
        assertEquals("2026-12-12", body["today"].toString().trim('"'))
        assertFalse("history" in body)
        assertEquals("Bearer tok", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun envia_elHistorialEnOrden() = runTest {
        val source = replying(HttpStatusCode.OK, answerJson())
        val history = listOf(
            AssistantTurn(AssistantRole.USER, "¿Cuánto gastamos este mes?"),
            AssistantTurn(AssistantRole.ASSISTANT, "Este mes llevan $412.300."),
        )

        ask(source, history)

        val expected = Json.parseToJsonElement(
            """[{"role":"USER","content":"¿Cuánto gastamos este mes?"},""" +
                """{"role":"ASSISTANT","content":"Este mes llevan $412.300."}]""",
        )
        assertEquals(expected, body(requests.single())["history"])
    }

    @Test
    fun respuestaSinCifras() = runTest {
        val result = ask(replying(HttpStatusCode.OK, answerJson(facts = "[]")))

        assertEquals(AssistantAnswer("Este mes llevan gastos.", emptyList(), usage), result.value())
    }

    @Test
    fun respuestaSinElCampoFacts() = runTest {
        val result = ask(replying(HttpStatusCode.OK, """{"answer":"No sé.","usage":$usageJson}"""))

        assertEquals(emptyList<AssistantFact>(), result.value().facts)
    }

    @Test
    fun respuestaConCifras_limitePorcentajeNegativoYNulos() = runTest {
        val facts = listOf(
            factJson(),
            factJson(limit = """{"amount":300000,"currency":"CLP"}""", percentage = "95.5"),
            factJson(percentage = "-12.3", type = "null"),
        ).joinToString(",", "[", "]")

        val result = ask(replying(HttpStatusCode.OK, answerJson(facts))).value()

        val first = result.facts[0]
        assertEquals("Gastos en Supermercado", first.label)
        assertEquals(Money(286_450, "CLP"), first.amount)
        assertNull(first.limit)
        assertNull(first.percentage)
        assertEquals(LocalDate.of(2026, 10, 1), first.from)
        assertEquals(today, first.to)
        assertEquals(MovementType.EXPENSE, first.type)
        assertEquals("c-1", first.categoryId)
        assertNull(first.tagId)
        assertEquals("u-2", first.memberId)
        assertEquals(Money(300_000, "CLP"), result.facts[1].limit)
        assertEquals(BigDecimal("95.5"), result.facts[1].percentage)
        assertEquals(BigDecimal("-12.3"), result.facts[2].percentage)
        assertNull(result.facts[2].type)
        assertEquals(usage, result.usage)
    }

    @Test
    fun respuestaMalFormada_esInvalidData() = runTest {
        val bad = listOf(
            "{}",
            "no es json",
            answerJson(answer = ""),
            answerJson("[${factJson(amount = """{"amount":10,"currency":"XXX1"}""")}]"),
            answerJson("[${factJson(percentage = "\"12.3\"")}]"),
            answerJson("[${factJson(from = "ayer")}]"),
            """{"answer":"Hola","facts":[],"usage":{"limit":30,"used":7,"remaining":23,"resetsAt":"mañana"}}""",
        )
        bad.forEach { json ->
            assertEquals(json, AssistantFailure.InvalidData, ask(replying(HttpStatusCode.OK, json)).failure())
        }
    }

    @Test
    fun errores_delBackend() = runTest {
        val cases = listOf(
            replying(HttpStatusCode.BadRequest, """{"error":"AI_ASSISTANCE.INVALID_QUESTION"}""") to
                AssistantFailure.InvalidQuestion,
            replying(HttpStatusCode.Forbidden, """{"error":"FAMILY.NOT_A_MEMBER"}""") to AssistantFailure.InsufficientRole,
            replying(
                HttpStatusCode.TooManyRequests,
                """{"error":"AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED","details":{"limit":30,"used":30,"resetsAt":"2026-12-13T03:00:00.000Z"}}""",
            ) to AssistantFailure.UsageLimit(Instant.parse("2026-12-13T03:00:00Z")),
            replying(HttpStatusCode.TooManyRequests) to AssistantFailure.UsageLimit(null),
            replying(HttpStatusCode.ServiceUnavailable, """{"error":"AI_ASSISTANCE.PROVIDER_UNAVAILABLE"}""") to
                AssistantFailure.ProviderUnavailable,
            replying(HttpStatusCode.InternalServerError) to AssistantFailure.Unknown,
            source { throw IOException("sin red") } to AssistantFailure.Network,
            source { throw HttpRequestTimeoutException("http://x", 45_000) } to AssistantFailure.Network,
        )
        cases.forEach { (source, expected) -> assertEquals(expected, ask(source).failure()) }
    }

    @Test
    fun noAtrapaLaCancelacion() {
        val source = source { throw CancellationException("cancelado") }
        assertThrows(CancellationException::class.java) { kotlinx.coroutines.runBlocking { ask(source) } }
    }

    @Test
    fun tras401_renuevaYReintentaConElMismoCuerpo() = runTest {
        val bodies = mutableListOf<String>()
        val client = HttpClient(
            MockEngine { request ->
                bodies += (request.body as TextContent).text
                if (request.headers[HttpHeaders.Authorization] == "Bearer old") {
                    respond("", HttpStatusCode.Unauthorized, jsonHeaders)
                } else {
                    respond(answerJson(), HttpStatusCode.OK, jsonHeaders)
                }
            },
        ) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            install(SessionAuth) {
                accessToken = { "old" }
                refresh = { RefreshOutcome.Refreshed("new") }
            }
        }

        val result = ask(AssistantRemoteDataSource(client, "http://localhost:3000"))

        assertEquals("Este mes llevan gastos.", result.value().answer)
        assertEquals(2, bodies.size)
        assertTrue(bodies[0] == bodies[1])
    }

    @Test
    fun toString_noIncluyeElTexto() {
        val answer = AssistantAnswer("Gastaron 1.000 en farmacia", emptyList(), usage)
        val turn = AssistantTurn(AssistantRole.USER, "secreto")
        assertFalse(answer.toString().contains("farmacia"))
        assertFalse(turn.toString().contains("secreto"))
    }
}
