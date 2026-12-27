package com.rocioplata.familyfinaiapp.data.ai

import com.rocioplata.familyfinaiapp.data.transfers.newTransfer
import com.rocioplata.familyfinaiapp.data.transfers.transferJson
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.session.Session
import com.rocioplata.familyfinaiapp.session.SessionFailure
import com.rocioplata.familyfinaiapp.session.SessionProvider
import com.rocioplata.familyfinaiapp.session.SessionUnavailableException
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
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class AiSuggestionsRepositoryImplTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val now = Instant.parse("2026-12-08T15:00:00Z")
    private val today = LocalDate.of(2026, 12, 8)
    private val resetsAt = "2026-12-09T03:00:00.000Z"

    private class Backend {
        val requests = mutableListOf<Pair<HttpMethod, String>>()
        var offline = false
        var gate: CompletableDeferred<Unit>? = null
        var usage = """{"limit":30,"used":4,"remaining":26,"resetsAt":"2026-12-09T03:00:00.000Z"}"""

        /** Respuesta por método y ruta; nula para las rutas sin configurar (responden 500). */
        var responder: (HttpMethod, String) -> Pair<HttpStatusCode, String>? = { _, _ -> null }
    }

    private class Connectivity(var online: Boolean = true) : ConnectivityObserver {
        override val isOnline: Flow<Boolean> get() = flowOf(online)
    }

    private class FixedSession(var failure: SessionFailure? = null) : SessionProvider {
        override suspend fun current(): Session {
            failure?.let { throw SessionUnavailableException(it) }
            return Session("u-1", "tok")
        }
    }

    private class Env(
        val repository: AiSuggestionsRepositoryImpl,
        val backend: Backend,
        val movements: FakeMovements,
        val connectivity: Connectivity,
        val session: FixedSession,
    )

    private fun env(): Env {
        val backend = Backend()
        val engine = MockEngine { request ->
            val path = request.url.encodedPath
            backend.requests += request.method to path
            backend.gate?.await()
            if (backend.offline) throw IOException("sin red")
            val custom = backend.responder(request.method, path)
            when {
                custom != null -> respond(custom.second, custom.first, jsonHeaders)
                path.endsWith("/ai-usage") -> respond(backend.usage, HttpStatusCode.OK, jsonHeaders)
                else -> respond("", HttpStatusCode.InternalServerError, jsonHeaders)
            }
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
        }
        val dates = MovementDates(Clock.fixed(now, ZoneOffset.UTC))
        val movements = FakeMovements()
        val connectivity = Connectivity()
        val session = FixedSession()
        val repository = AiSuggestionsRepositoryImpl(
            AiSuggestionsRemoteDataSource(client, "http://x", dates),
            movements,
            session,
            connectivity,
        )
        return Env(repository, backend, movements, connectivity, session)
    }

    private fun suggestionJson(id: String, expiresAt: String = "2026-12-09T15:00:00.000Z") =
        """{"id":"$id","source":"TEXT","type":"EXPENSE","amount":{"amount":12000,"currency":"CLP"},""" +
            """"categoryId":"c-1","tagId":null,"occurredOn":"2026-12-08T15:00:00.000Z","title":"Almuerzo",""" +
            """"confidence":0.8,"expiresAt":"$expiresAt","rawInput":"almuerzo 12000"}"""

    private val movementJson =
        """{"id":"m-1","type":"EXPENSE","amount":{"amount":12000,"currency":"CLP"},"categoryId":"c-1",""" +
            """"tagId":null,"paymentMethodId":"p-1","title":"Almuerzo","note":null,""" +
            """"occurredOn":"2026-12-08T15:00:00.000Z","createdAt":"2026-12-08T15:00:00.000Z"}"""

    private fun receiptJson(id: String) =
        """{"id":"$id","source":"RECEIPT","type":"EXPENSE","amount":{"amount":34990,"currency":"CLP"},""" +
            """"categoryId":null,"tagId":null,"occurredOn":"2026-12-08T15:00:00.000Z","title":"Lider",""" +
            """"confidence":0.6,"expiresAt":"2026-12-09T15:00:00.000Z","merchantName":"Lider"}"""

    private val receipt = ReceiptImage(byteArrayOf(1, 2, 3))

    private val reviewed = NewMovement(Money(12_000, "CLP"), "c-1", null, "p-1", "Almuerzo", null, today)

    private fun error(status: HttpStatusCode, code: String) = status to """{"error":"$code"}"""

    private suspend fun Env.ids(familyId: String = "f-1") = repository.pending(familyId).first()?.map { it.id }

    /** Deja cargadas las pendientes `s-1` y `s-2` de `f-1`. */
    private suspend fun loaded(): Env {
        val env = env()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Get && p.endsWith("/suggestions")) {
                HttpStatusCode.OK to "[${suggestionJson("s-1")},${suggestionJson("s-2")}]"
            } else {
                null
            }
        }
        env.repository.refreshPending("f-1")
        env.backend.requests.clear()
        return env
    }

    @Test
    fun sinDatos_cuotaYPendientesSonNulas() = runTest {
        val env = env()

        assertNull(env.repository.usage.first())
        assertNull(env.repository.pending("f-1").first())
    }

    @Test
    fun sinConexion_nadaLlamaAlBackend() = runTest {
        val env = loaded()
        env.connectivity.online = false
        val offline = AiSuggestionResult.Failure(AiSuggestionFailure.Offline)

        assertEquals(offline, env.repository.refreshUsage("f-1"))
        assertEquals(offline, env.repository.refreshPending("f-1"))
        assertEquals(offline, env.repository.suggest("f-1", "texto", supportsTransfers = false))
        assertEquals(offline, env.repository.suggestFromReceipt("f-1", receipt))
        assertEquals(offline, env.repository.confirm("f-1", "s-1", reviewed))
        assertEquals(offline, env.repository.discard("f-1", "s-1"))
        assertEquals(emptyList<Pair<HttpMethod, String>>(), env.backend.requests)
        assertEquals(listOf("s-1", "s-2"), env.ids())
    }

    @Test
    fun recargas_guardanCuotaYPendientesPorFamilia() = runTest {
        val env = loaded()

        env.repository.refreshUsage("f-1")

        assertEquals(AiUsage(30, 4, 26, Instant.parse(resetsAt)), env.repository.usage.first())
        assertEquals(listOf("s-1", "s-2"), env.ids())
        assertNull(env.repository.pending("f-2").first())
    }

    @Test
    fun recargaFallida_conservaLaLista() = runTest {
        val env = loaded()
        env.backend.offline = true

        assertEquals(
            AiSuggestionResult.Failure(AiSuggestionFailure.Network),
            env.repository.refreshPending("f-1"),
        )
        assertEquals(listOf("s-1", "s-2"), env.ids())
    }

    @Test
    fun sugerir_añadeALaListaCargadaYConsultaLaCuota() = runTest {
        val env = loaded()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/text")) HttpStatusCode.Created to suggestionJson("s-3") else null
        }
        env.backend.usage = """{"limit":30,"used":5,"remaining":25,"resetsAt":"$resetsAt"}"""

        val result = env.repository.suggest("f-1", "almuerzo 12000", supportsTransfers = false)

        assertEquals("s-3", (result as AiSuggestionResult.Success).value.id)
        assertEquals(listOf("s-1", "s-2", "s-3"), env.ids())
        assertEquals(25, env.repository.usage.first()?.remaining)
        assertEquals(HttpMethod.Get to "/families/f-1/ai-usage", env.backend.requests.last())
    }

    @Test
    fun sugerir_sinListaCargada_noCreaUnaListaParcial() = runTest {
        val env = env()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/text")) HttpStatusCode.Created to suggestionJson("s-3") else null
        }

        env.repository.suggest("f-1", "almuerzo 12000", supportsTransfers = false)

        assertNull(env.repository.pending("f-1").first())
    }

    @Test
    fun recibo_añadeALaListaCargadaYConsultaLaCuota() = runTest {
        val env = loaded()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/receipt")) HttpStatusCode.Created to receiptJson("r-1") else null
        }
        env.backend.usage = """{"limit":30,"used":5,"remaining":25,"resetsAt":"$resetsAt"}"""

        val result = env.repository.suggestFromReceipt("f-1", receipt)

        assertEquals(SuggestionInput.Receipt("Lider"), (result as AiSuggestionResult.Success).value.input)
        assertEquals(listOf("s-1", "s-2", "r-1"), env.ids())
        assertEquals(25, env.repository.usage.first()?.remaining)
        assertEquals(HttpMethod.Post to "/families/f-1/suggestions/receipt", env.backend.requests.first())
    }

    @Test
    fun reciboConCuotaAgotada_dejaLaCuotaEnCero() = runTest {
        val env = loaded()
        env.repository.refreshUsage("f-1")
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/receipt")) {
                HttpStatusCode.TooManyRequests to
                    """{"error":"AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED","details":{"resetsAt":"2026-12-09T04:00:00.000Z"}}"""
            } else {
                null
            }
        }

        env.repository.suggestFromReceipt("f-1", receipt)

        assertEquals(AiUsage(30, 30, 0, Instant.parse("2026-12-09T04:00:00Z")), env.repository.usage.first())
        assertEquals(listOf("s-1", "s-2"), env.ids())
    }

    @Test
    fun reciboIlegible_noTocaLaLista() = runTest {
        val env = loaded()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/receipt")) {
                error(HttpStatusCode.BadRequest, "AI_ASSISTANCE.UNREADABLE_RECEIPT")
            } else {
                null
            }
        }

        assertEquals(
            AiSuggestionResult.Failure(AiSuggestionFailure.UnreadableReceipt),
            env.repository.suggestFromReceipt("f-1", receipt),
        )
        assertEquals(listOf("s-1", "s-2"), env.ids())
    }

    @Test
    fun reciboQueLlegaTrasTerminarLaSesion_noSeAñade() = runTest {
        val env = loaded()
        env.backend.gate = CompletableDeferred()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/receipt")) HttpStatusCode.Created to receiptJson("r-1") else null
        }
        val sent = async { env.repository.suggestFromReceipt("f-1", receipt) }
        yield()

        env.repository.clear()
        env.backend.gate?.complete(Unit)
        sent.await()

        assertNull(env.repository.pending("f-1").first())
        assertNull(env.repository.usage.first())
    }

    @Test
    fun cuotaAgotada_dejaLaCuotaEnCeroConLaHoraDeRenovacion() = runTest {
        val env = loaded()
        env.repository.refreshUsage("f-1")
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/text")) {
                HttpStatusCode.TooManyRequests to
                    """{"error":"AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED","details":{"resetsAt":"2026-12-09T04:00:00.000Z"}}"""
            } else {
                null
            }
        }
        env.backend.requests.clear()

        env.repository.suggest("f-1", "texto", supportsTransfers = false)

        assertEquals(
            AiUsage(30, 30, 0, Instant.parse("2026-12-09T04:00:00Z")),
            env.repository.usage.first(),
        )
        assertEquals(listOf(HttpMethod.Post to "/families/f-1/suggestions/text"), env.backend.requests)
    }

    @Test
    fun cuotaAgotadaSinCuotaConocida_laConsulta() = runTest {
        val env = loaded()
        env.backend.usage = """{"limit":30,"used":30,"remaining":0,"resetsAt":"$resetsAt"}"""
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/text")) {
                error(HttpStatusCode.TooManyRequests, "AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED")
            } else {
                null
            }
        }

        env.repository.suggest("f-1", "texto", supportsTransfers = false)

        assertEquals(0, env.repository.usage.first()?.remaining)
    }

    @Test
    fun confirmar_quitaLaPendienteYRegistraElMovimiento() = runTest {
        val env = loaded()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/confirm")) HttpStatusCode.Created to movementJson else null
        }

        val result = env.repository.confirm("f-1", "s-1", reviewed)

        val movement = (result as AiSuggestionResult.Success).value
        assertEquals("u-1", movement.recordedBy)
        assertEquals(listOf(movement), env.movements.recorded)
        assertEquals(listOf("s-2"), env.ids())
    }

    @Test
    fun confirmarOdescartarUnaQueYaNoEsta_laQuitaDeLaLista() = runTest {
        val env = loaded()
        env.backend.responder = { _, p ->
            when {
                p.endsWith("/confirm") -> error(HttpStatusCode.BadRequest, "AI_ASSISTANCE.SUGGESTION_EXPIRED")
                p.endsWith("/s-2") -> error(HttpStatusCode.NotFound, "AI_ASSISTANCE.SUGGESTION_NOT_FOUND")
                else -> null
            }
        }

        assertEquals(
            AiSuggestionResult.Failure(AiSuggestionFailure.Gone),
            env.repository.confirm("f-1", "s-1", reviewed),
        )
        assertEquals(
            AiSuggestionResult.Failure(AiSuggestionFailure.Gone),
            env.repository.discard("f-1", "s-2"),
        )
        assertEquals(emptyList<String>(), env.ids())
        assertEquals(emptyList<Any>(), env.movements.recorded)
    }

    @Test
    fun otrosFallos_noTocanLaLista() = runTest {
        val env = loaded()
        env.backend.responder = { _, p ->
            if (p.endsWith("/confirm")) {
                error(HttpStatusCode.BadRequest, "FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_ACTIVE")
            } else {
                null
            }
        }

        env.repository.confirm("f-1", "s-1", reviewed)
        env.repository.discard("f-1", "s-2")

        assertEquals(listOf("s-1", "s-2"), env.ids())
        assertEquals(emptyList<Any>(), env.movements.recorded)
    }

    @Test
    fun descartar_quitaLaPendiente() = runTest {
        val env = loaded()
        env.backend.responder = { m, _ -> if (m == HttpMethod.Delete) HttpStatusCode.NoContent to "" else null }

        assertEquals(AiSuggestionResult.Success(Unit), env.repository.discard("f-1", "s-1"))
        assertEquals(listOf("s-2"), env.ids())
    }

    @Test
    fun confirmarSinSesion_noLlamaAlBackend() = runTest {
        val env = loaded()
        env.session.failure = SessionFailure.NOT_SIGNED_IN

        assertEquals(
            AiSuggestionResult.Failure(AiSuggestionFailure.Unauthorized),
            env.repository.confirm("f-1", "s-1", reviewed),
        )
        assertEquals(emptyList<Pair<HttpMethod, String>>(), env.backend.requests)
    }

    @Test
    fun clear_olvidaTodo_yDescartaLoQueLlegaDespues() = runTest {
        val env = loaded()
        env.repository.refreshUsage("f-1")
        env.backend.gate = CompletableDeferred()
        env.backend.responder = { m, p ->
            if (m == HttpMethod.Post && p.endsWith("/confirm")) HttpStatusCode.Created to movementJson else null
        }
        val pending = async { env.repository.confirm("f-1", "s-1", reviewed) }
        val usage = async { env.repository.refreshUsage("f-1") }
        yield()

        env.repository.clear()
        env.backend.gate?.complete(Unit)
        pending.await()
        usage.await()

        assertNull(env.repository.usage.first())
        assertNull(env.repository.pending("f-1").first())
        assertEquals(emptyList<Any>(), env.movements.recorded)
    }

    // --- Cuota compartida con el Asistente (018: T-07) ---

    private val otherUsage = AiUsage(30, 9, 21, Instant.parse("2026-12-09T03:00:00Z"))

    @Test
    fun updateUsage_fijaLaCuotaSinLlamar() = runTest {
        val env = env()

        env.repository.updateUsage(otherUsage, env.repository.usageMark())

        assertEquals(otherUsage, env.repository.usage.first())
        assertEquals(emptyList<Pair<HttpMethod, String>>(), env.backend.requests)
    }

    @Test
    fun markUsageExhausted_conCuotaConocida_laDejaEnCeroSinLlamar() = runTest {
        val env = env()
        env.repository.updateUsage(otherUsage, env.repository.usageMark())

        env.repository.markUsageExhausted("f-1", Instant.parse("2026-12-09T04:00:00Z"), env.repository.usageMark())

        assertEquals(AiUsage(30, 30, 0, Instant.parse("2026-12-09T04:00:00Z")), env.repository.usage.first())
        assertEquals(emptyList<Pair<HttpMethod, String>>(), env.backend.requests)
    }

    @Test
    fun markUsageExhausted_sinHora_conservaLaConocida_ySinCuotaLaConsulta() = runTest {
        val env = env()
        env.repository.updateUsage(otherUsage, env.repository.usageMark())
        env.repository.markUsageExhausted("f-1", null, env.repository.usageMark())
        assertEquals(otherUsage.resetsAt, env.repository.usage.first()?.resetsAt)

        val fresh = env()
        fresh.backend.usage = """{"limit":30,"used":30,"remaining":0,"resetsAt":"$resetsAt"}"""
        fresh.repository.markUsageExhausted("f-1", null, fresh.repository.usageMark())
        assertEquals(0, fresh.repository.usage.first()?.remaining)
        assertEquals(listOf(HttpMethod.Get to "/families/f-1/ai-usage"), fresh.backend.requests)
    }

    @Test
    fun conLaMarcaDeUnaSesionTerminada_noSeAplica() = runTest {
        val env = env()
        val before = env.repository.usageMark()
        env.repository.clear()

        env.repository.updateUsage(otherUsage, before)
        env.repository.markUsageExhausted("f-1", null, before)

        assertNull(env.repository.usage.first())
        assertEquals(emptyList<Pair<HttpMethod, String>>(), env.backend.requests)
    }

    // --- Transferencias entre familias (021, T-25) ---

    @Test
    fun confirmarTransferencia_quitaLaPendienteYAplicaLasDosPartes() = runTest {
        val env = loaded()
        env.backend.responder = { _, p -> if (p.endsWith("/confirm")) HttpStatusCode.Created to transferJson() else null }

        // `transferJson` responde siempre con el id «tr-1»: lo que cuenta aquí es que se quita la sugerencia confirmada.
        val result = env.repository.confirmTransfer("f-1", newTransfer.copy(id = "s-1"))

        val transfer = (result as AiSuggestionResult.Success).value
        assertEquals(listOf(mapOf("f-1" to transfer.own, "f-2" to transfer.counterpart)), env.movements.applied)
        assertEquals(emptyList<Any>(), env.movements.recorded)
        assertEquals(listOf("s-2"), env.ids())
    }

    @Test
    fun confirmarTransferenciaDeUnaQueYaNoEsta_laQuitaSinAplicarNada() = runTest {
        val env = loaded()
        env.backend.responder = { _, p ->
            if (p.endsWith("/confirm")) error(HttpStatusCode.BadRequest, "AI_ASSISTANCE.SUGGESTION_EXPIRED") else null
        }

        val result = env.repository.confirmTransfer("f-1", newTransfer.copy(id = "s-1"))

        assertEquals(AiSuggestionResult.Failure(AiSuggestionFailure.Gone), result)
        assertEquals(listOf("s-2"), env.ids())
        assertEquals(emptyList<Any>(), env.movements.applied)
    }

    @Test
    fun confirmarTransferenciaSinConexion_noLlama() = runTest {
        val env = loaded()
        val before = env.backend.requests.size
        env.connectivity.online = false

        val result = env.repository.confirmTransfer("f-1", newTransfer.copy(id = "s-1"))

        assertEquals(AiSuggestionResult.Failure(AiSuggestionFailure.Offline), result)
        assertEquals(before, env.backend.requests.size)
        assertEquals(listOf("s-1", "s-2"), env.ids())
    }
}
