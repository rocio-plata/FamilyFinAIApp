package com.rocioplata.familyfinaiapp.data.ai

import com.rocioplata.familyfinaiapp.data.transfers.newTransfer
import com.rocioplata.familyfinaiapp.data.transfers.transferJson
import com.rocioplata.familyfinaiapp.domain.ai.SuggestedTransfer
import com.rocioplata.familyfinaiapp.domain.ai.TransferIssue
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import kotlinx.serialization.json.JsonPrimitive
import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.session.RefreshOutcome
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AiSuggestionsRemoteDataSourceTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val zone = ZoneId.of("America/Santiago")

    // 2026-12-08 15:00 UTC = 12:00 en Santiago (verano, UTC-3).
    private val now = Instant.parse("2026-12-08T15:00:00.123456Z")
    private val today = LocalDate.of(2026, 12, 8)
    private val dates = MovementDates(Clock.fixed(now, zone))
    private val requests = mutableListOf<HttpRequestData>()

    private val suggestion = AiSuggestion(
        id = "s-1",
        type = MovementType.EXPENSE,
        amount = Money(18_500, "CLP"),
        categoryId = "c-1",
        tagId = null,
        date = today,
        title = "Farmacia",
        confidence = 0.8,
        expiresAt = Instant.parse("2026-12-09T15:00:00Z"),
        input = SuggestionInput.Text("18500 farmacia"),
    )

    private val reviewed = NewMovement(
        amount = Money(18_000, "CLP"),
        categoryId = "c-2",
        tagId = null,
        paymentMethodId = "p-1",
        title = "Farmacia Ahumada",
        note = null,
        date = today.minusDays(1),
    )

    private fun source(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): AiSuggestionsRemoteDataSource {
        val client = HttpClient(MockEngine { requests += it; handler(it) }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            install(SessionAuth) { accessToken = { "tok" } }
        }
        return AiSuggestionsRemoteDataSource(client, "http://localhost:3000/", dates)
    }

    private fun replying(status: HttpStatusCode, body: String = "") = source { respond(body, status, jsonHeaders) }

    private fun suggestionJson(
        id: String = "s-1",
        source: String = "TEXT",
        type: String = "EXPENSE",
        amount: Long = 18_500,
        currency: String = "CLP",
        categoryId: String? = "c-1",
        occurredOn: String = "2026-12-08T14:00:00.000Z",
        title: String? = "Farmacia",
        confidence: String = "0.8",
        expiresAt: String = "2026-12-09T15:00:00.000Z",
        rawInput: String? = "18500 farmacia",
        merchantName: String? = null,
    ) = """{"id":"$id","familyId":"f-1","requestedBy":"u-1","status":"PENDING","source":"$source",""" +
        """"type":"$type","amount":{"amount":$amount,"currency":"$currency"},""" +
        """"categoryId":${categoryId.json()},"tagId":null,"occurredOn":"$occurredOn",""" +
        """"title":${title.json()},"confidence":$confidence,"expiresAt":"$expiresAt"""" +
        (rawInput?.let { ""","rawInput":"$it"""" } ?: "") +
        (merchantName?.let { ""","merchantName":"$it"""" } ?: "") + "}"

    private fun movementJson(occurredOn: String = "2026-12-07T15:00:00.000Z") =
        """{"id":"m-1","type":"EXPENSE","amount":{"amount":18000,"currency":"CLP"},"categoryId":"c-2",""" +
            """"tagId":null,"paymentMethodId":"p-1","title":"Farmacia Ahumada","note":null,""" +
            """"occurredOn":"$occurredOn","createdAt":"2026-12-08T15:00:00.000Z"}"""

    private fun error(code: String, details: String = "") =
        """{"error":"$code","message":"no se lee"${if (details.isEmpty()) "" else ""","details":$details"""}}"""

    private fun String?.json() = this?.let { "\"$it\"" } ?: "null"

    private fun <T> AiSuggestionResult<T>.failure(): AiSuggestionFailure =
        (this as AiSuggestionResult.Failure).failure

    private fun <T> AiSuggestionResult<T>.value(): T = (this as AiSuggestionResult.Success).value

    private fun HttpRequestData.json(): JsonObject = Json.parseToJsonElement((body as TextContent).text).jsonObject

    @Test
    fun cuota_pideLaRutaDeLaFamiliaYEnviaBearer() = runTest {
        val source = replying(
            HttpStatusCode.OK,
            """{"limit":30,"used":4,"remaining":26,"resetsAt":"2026-12-09T03:00:00.000Z"}""",
        )

        val result = source.usage("f-1")

        assertEquals(AiUsage(30, 4, 26, Instant.parse("2026-12-09T03:00:00Z")), result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/families/f-1/ai-usage", request.url.encodedPath)
        assertEquals("Bearer tok", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun pendientes_incluyenLasDeReciboYOmitenLasMalFormadas() = runTest {
        val body = "[" + listOf(
            suggestionJson(),
            suggestionJson(
                id = "receipt",
                source = "RECEIPT",
                rawInput = null,
                title = "Lider",
                merchantName = "Lider Express",
            ),
            suggestionJson(id = "text-without-input", rawInput = null),
            suggestionJson(id = "other-source", source = "VOICE"),
            suggestionJson(id = "bad-type", type = "TRANSFER"),
            suggestionJson(id = "bad-date", expiresAt = "mañana"),
        ).joinToString(",") + "]"
        val source = replying(HttpStatusCode.OK, body)

        val result = source.pending("f-1")

        val receipt = suggestion.copy(id = "receipt", title = "Lider", input = SuggestionInput.Receipt("Lider Express"))
        assertEquals(listOf(suggestion, receipt), result.value())
        assertEquals("/families/f-1/suggestions", requests.single().url.encodedPath)
    }

    @Test
    fun pendienteDeReciboSinComercio_usaElConceptoOComercioDesconocido() = runTest {
        val body = "[" + listOf(
            suggestionJson(id = "with-title", source = "RECEIPT", rawInput = null, title = "Farmacia"),
            suggestionJson(id = "blank", source = "RECEIPT", rawInput = null, title = null, merchantName = " "),
        ).joinToString(",") + "]"

        val inputs = replying(HttpStatusCode.OK, body).pending("f-1").value().map { it.input }

        assertEquals(
            listOf(SuggestionInput.Receipt("Farmacia"), SuggestionInput.Receipt("Comercio desconocido")),
            inputs,
        )
    }

    @Test
    fun recibo_enviaLaImagenEnElCampoFileComoJpegConNombreGenerico() = runTest {
        val bytes = "JPEG-BYTES".toByteArray()
        val source = replying(
            HttpStatusCode.Created,
            suggestionJson(source = "RECEIPT", rawInput = null, title = "Lider", merchantName = "Lider Express"),
        )

        val result = source.suggestFromReceipt("f-1", ReceiptImage(bytes))

        assertEquals(
            suggestion.copy(title = "Lider", input = SuggestionInput.Receipt("Lider Express")),
            result.value(),
        )
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/families/f-1/suggestions/receipt", request.url.encodedPath)
        assertEquals("Bearer tok", request.headers[HttpHeaders.Authorization])
        assertTrue(request.body.contentType!!.match(ContentType.MultiPart.FormData))
        val body = String(request.body.toByteArray(), Charsets.ISO_8859_1)
        assertEquals(1, Regex("Content-Disposition").findAll(body).count())
        assertTrue(body, body.contains("name=file"))
        assertTrue(body, body.contains("filename=\"receipt.jpg\""))
        assertTrue(body, body.contains("Content-Type: image/jpeg"))
        assertTrue(body, body.contains("JPEG-BYTES"))
    }

    @Test
    fun recibo_trasRenovarLaSesion_seReenviaEntero() = runTest {
        val bodies = mutableListOf<String>()
        val client = HttpClient(
            MockEngine { request ->
                bodies += String(request.body.toByteArray(), Charsets.ISO_8859_1)
                if (request.headers[HttpHeaders.Authorization] == "Bearer old") {
                    respond("", HttpStatusCode.Unauthorized, jsonHeaders)
                } else {
                    val json = suggestionJson(source = "RECEIPT", rawInput = null, merchantName = "Lider")
                    respond(json, HttpStatusCode.Created, jsonHeaders)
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
        val source = AiSuggestionsRemoteDataSource(client, "http://localhost:3000/", dates)

        val result = source.suggestFromReceipt("f-1", ReceiptImage("JPEG-BYTES".toByteArray()))

        assertEquals(SuggestionInput.Receipt("Lider"), result.value().input)
        assertEquals(2, bodies.size)
        assertTrue(bodies.all { it.contains("JPEG-BYTES") })
    }

    @Test
    fun recibo_noAceptaUnaRespuestaDeTexto() = runTest {
        val source = replying(HttpStatusCode.Created, suggestionJson())

        val result = source.suggestFromReceipt("f-1", ReceiptImage(byteArrayOf(1)))

        assertEquals(AiSuggestionFailure.InvalidData, result.failure())
    }

    @Test
    fun recibo_fallosDelBackendYDeRed() = runTest {
        val image = ReceiptImage(byteArrayOf(1))
        val cases = listOf(
            replying(HttpStatusCode.BadRequest, error("AI_ASSISTANCE.UNREADABLE_RECEIPT")) to
                AiSuggestionFailure.UnreadableReceipt,
            replying(HttpStatusCode.BadRequest, error("AI_ASSISTANCE.UNSUPPORTED_IMAGE_TYPE")) to
                AiSuggestionFailure.UnsupportedImage,
            replying(HttpStatusCode.PayloadTooLarge) to AiSuggestionFailure.UnsupportedImage,
            replying(
                HttpStatusCode.TooManyRequests,
                error("AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED", """{"resetsAt":"2026-12-09T03:00:00.000Z"}"""),
            ) to AiSuggestionFailure.UsageLimit(Instant.parse("2026-12-09T03:00:00Z")),
            replying(HttpStatusCode.ServiceUnavailable, error("AI_ASSISTANCE.PROVIDER_UNAVAILABLE")) to
                AiSuggestionFailure.ProviderUnavailable,
            source { throw IOException("sin red") } to AiSuggestionFailure.Network,
        )

        cases.forEach { (source, expected) ->
            assertEquals(expected.toString(), expected, source.suggestFromReceipt("f-1", image).failure())
        }
    }

    @Test
    fun sugerirTexto_noAceptaUnaRespuestaDeRecibo() = runTest {
        val source = replying(HttpStatusCode.Created, suggestionJson(source = "RECEIPT", merchantName = "Lider"))

        assertEquals(AiSuggestionFailure.InvalidData, source.suggest("f-1", "texto", supportsTransfers = false).failure())
    }

    @Test
    fun sugerir_enviaElTextoYConvierteLaRespuesta() = runTest {
        val source = replying(HttpStatusCode.Created, suggestionJson(categoryId = null, title = null, confidence = "0.5"))

        val result = source.suggest("f-1", "18500 farmacia", supportsTransfers = false)

        assertEquals(suggestion.copy(categoryId = null, title = null, confidence = 0.5), result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/families/f-1/suggestions/text", request.url.encodedPath)
        assertEquals("\"18500 farmacia\"", request.json()["rawText"].toString())
    }

    @Test
    fun sugerir_laFechaPropuestaEsElDiaEnLaZonaDelDispositivo() = runTest {
        // 02:00 UTC del 9 es el 8 a las 23:00 en Santiago.
        val source = replying(HttpStatusCode.Created, suggestionJson(occurredOn = "2026-12-09T02:00:00.000Z"))

        assertEquals(today, source.suggest("f-1", "texto", supportsTransfers = false).value().date)
    }

    @Test
    fun confirmar_enviaTodosLosValoresConEtiquetaNulaExplicitaYSinObservacionVacia() = runTest {
        val source = replying(HttpStatusCode.Created, movementJson())

        val result = source.confirm("f-1", "s-1", reviewed.copy(note = "  "), recordedBy = "u-1")

        val expected = Movement(
            id = "m-1",
            type = MovementType.EXPENSE,
            amount = Money(18_000, "CLP"),
            categoryId = "c-2",
            tagId = null,
            paymentMethodId = "p-1",
            title = "Farmacia Ahumada",
            note = null,
            date = today.minusDays(1),
            recordedBy = "u-1",
            createdAt = Instant.parse("2026-12-08T15:00:00Z"),
        )
        assertEquals(expected, result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/families/f-1/suggestions/s-1/confirm", request.url.encodedPath)
        val body = request.json()
        assertEquals("18000", body["amount"].toString())
        assertEquals("\"CLP\"", body["currency"].toString())
        assertEquals("\"c-2\"", body["categoryId"].toString())
        assertEquals(JsonNull, body["tagId"])
        // Un día pasado se envía a las 12:00 de ese día en la zona del dispositivo.
        assertEquals("\"2026-12-07T15:00:00Z\"", body["occurredOn"].toString())
        assertEquals("\"Farmacia Ahumada\"", body["title"].toString())
        assertEquals("\"p-1\"", body["paymentMethodId"].toString())
        assertFalse(body.containsKey("note"))
    }

    @Test
    fun confirmar_hoyEnviaElInstanteActualYLaObservacionYLaEtiqueta() = runTest {
        val source = replying(HttpStatusCode.Created, movementJson(occurredOn = "2026-12-08T15:00:00.123Z"))

        source.confirm("f-1", "s-1", reviewed.copy(date = today, tagId = "t-1", note = "remedios"), "u-1")

        val body = requests.single().json()
        assertEquals("\"2026-12-08T15:00:00.123Z\"", body["occurredOn"].toString())
        assertEquals("\"t-1\"", body["tagId"].toString())
        assertEquals("\"remedios\"", body["note"].toString())
    }

    @Test
    fun descartar_noEnviaCuerpoNiContentType() = runTest {
        val source = replying(HttpStatusCode.NoContent)

        assertEquals(Unit, source.discard("f-1", "s-1").value())
        val request = requests.single()
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("/families/f-1/suggestions/s-1", request.url.encodedPath)
        assertNull(request.body.contentType)
        assertNull(request.headers[HttpHeaders.ContentType])
    }

    @Test
    fun cuotaAgotada_traeLaHoraDeRenovacion() = runTest {
        val source = replying(
            HttpStatusCode.TooManyRequests,
            error(
                "AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED",
                """{"limit":30,"used":30,"resetsAt":"2026-12-09T03:00:00.000Z"}""",
            ),
        )

        assertEquals(
            AiSuggestionFailure.UsageLimit(Instant.parse("2026-12-09T03:00:00Z")),
            source.suggest("f-1", "texto", supportsTransfers = false).failure(),
        )
    }

    @Test
    fun cuotaAgotadaSinDetalles_noTraeHora() = runTest {
        val source = replying(HttpStatusCode.TooManyRequests, "")

        assertEquals(AiSuggestionFailure.UsageLimit(null), source.suggest("f-1", "texto", supportsTransfers = false).failure())
    }

    @Test
    fun codigosDeIa_seTraducen() = runTest {
        val cases = listOf(
            Triple(HttpStatusCode.BadRequest, "AI_ASSISTANCE.UNPARSEABLE_TEXT", AiSuggestionFailure.Unparseable),
            Triple(
                HttpStatusCode.BadRequest,
                "AI_ASSISTANCE.UNREADABLE_RECEIPT",
                AiSuggestionFailure.UnreadableReceipt,
            ),
            Triple(
                HttpStatusCode.BadRequest,
                "AI_ASSISTANCE.UNSUPPORTED_IMAGE_TYPE",
                AiSuggestionFailure.UnsupportedImage,
            ),
            Triple(HttpStatusCode.PayloadTooLarge, "FST_REQ_FILE_TOO_LARGE", AiSuggestionFailure.UnsupportedImage),
            Triple(
                HttpStatusCode.ServiceUnavailable,
                "AI_ASSISTANCE.PROVIDER_UNAVAILABLE",
                AiSuggestionFailure.ProviderUnavailable,
            ),
            Triple(HttpStatusCode.BadRequest, "AI_ASSISTANCE.SUGGESTION_EXPIRED", AiSuggestionFailure.Gone),
            Triple(HttpStatusCode.BadRequest, "AI_ASSISTANCE.SUGGESTION_NOT_PENDING", AiSuggestionFailure.Gone),
            Triple(HttpStatusCode.NotFound, "AI_ASSISTANCE.SUGGESTION_NOT_FOUND", AiSuggestionFailure.Gone),
            Triple(HttpStatusCode.BadRequest, "AI_ASSISTANCE.CATEGORY_REQUIRED", AiSuggestionFailure.CategoryRequired),
            Triple(HttpStatusCode.BadRequest, "HTTP.INVALID_REQUEST_BODY", AiSuggestionFailure.InvalidData),
            Triple(HttpStatusCode.Unauthorized, "AUTH.UNAUTHORIZED", AiSuggestionFailure.Unauthorized),
            Triple(HttpStatusCode.InternalServerError, "INTERNAL", AiSuggestionFailure.Unknown),
        )

        cases.forEach { (status, code, expected) ->
            val source = replying(status, error(code))

            assertEquals(code, expected, source.confirm("f-1", "s-1", reviewed, "u-1").failure())
        }
    }

    @Test
    fun codigosDelAltaDeMovimientos_seTraducenComoEnLa007() = runTest {
        val cases = listOf(
            Triple(
                HttpStatusCode.BadRequest,
                "FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_ACTIVE",
                MovementFailure.PaymentMethodUnavailable,
            ),
            Triple(
                HttpStatusCode.NotFound,
                "FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND",
                MovementFailure.PaymentMethodUnavailable,
            ),
            Triple(HttpStatusCode.BadRequest, "FINANCIAL.CATEGORY_NOT_ACTIVE", MovementFailure.CategoryUnavailable),
            Triple(
                HttpStatusCode.BadRequest,
                "FINANCIAL_TRACKING.TAG_DOES_NOT_BELONG_TO_CATEGORY",
                MovementFailure.TagUnavailable,
            ),
            Triple(HttpStatusCode.Conflict, "SHARED.CURRENCY_MISMATCH", MovementFailure.CurrencyMismatch),
            Triple(HttpStatusCode.BadRequest, "FINANCIAL_TRACKING.INVALID_NOTE", MovementFailure.InvalidData),
            Triple(HttpStatusCode.Forbidden, "FAMILY.NOT_A_MEMBER", MovementFailure.NotAllowed),
        )

        cases.forEach { (status, code, expected) ->
            val source = replying(status, error(code))

            assertEquals(
                code,
                AiSuggestionFailure.Movement(expected),
                source.confirm("f-1", "s-1", reviewed, "u-1").failure(),
            )
        }
    }

    @Test
    fun errorSinCuerpo_seTraducePorEstado() = runTest {
        assertEquals(
            AiSuggestionFailure.ProviderUnavailable,
            replying(HttpStatusCode.ServiceUnavailable).suggest("f-1", "texto", supportsTransfers = false).failure(),
        )
        assertEquals(AiSuggestionFailure.InvalidData, replying(HttpStatusCode.BadRequest).usage("f-1").failure())
        assertEquals(AiSuggestionFailure.Unknown, replying(HttpStatusCode.BadGateway).pending("f-1").failure())
        assertEquals(
            AiSuggestionFailure.Movement(MovementFailure.NotAllowed),
            replying(HttpStatusCode.Forbidden).discard("f-1", "s-1").failure(),
        )
    }

    @Test
    fun sinRedOTiempoAgotado_esFalloDeRed() = runTest {
        val offline = source { throw IOException("sin red") }
        val timeout = source { throw HttpRequestTimeoutException("http://x", 1) }

        assertEquals(AiSuggestionFailure.Network, offline.suggest("f-1", "texto", supportsTransfers = false).failure())
        assertEquals(AiSuggestionFailure.Network, timeout.confirm("f-1", "s-1", reviewed, "u-1").failure())
    }

    @Test
    fun datosMalFormados_noSeAceptan() = runTest {
        assertEquals(
            AiSuggestionFailure.InvalidData,
            replying(HttpStatusCode.OK, """{"limit":30}""").usage("f-1").failure(),
        )
        assertEquals(
            AiSuggestionFailure.InvalidData,
            replying(HttpStatusCode.OK, """{"limit":30,"used":1,"remaining":29,"resetsAt":"x"}""").usage("f-1")
                .failure(),
        )
        assertEquals(AiSuggestionFailure.InvalidData, replying(HttpStatusCode.OK, "{}").pending("f-1").failure())
        listOf(
            suggestionJson(confidence = "1.5"),
            suggestionJson(rawInput = null),
            suggestionJson(source = "RECEIPT"),
            suggestionJson(currency = "XXX1"),
        ).forEach { body ->
            assertEquals(
                body,
                AiSuggestionFailure.InvalidData,
                replying(HttpStatusCode.Created, body).suggest("f-1", "texto", supportsTransfers = false).failure(),
            )
        }
        assertEquals(
            AiSuggestionFailure.InvalidData,
            replying(HttpStatusCode.Created, """{"id":"m-1"}""").confirm("f-1", "s-1", reviewed, "u-1").failure(),
        )
    }

    @Test
    fun cancelacion_seRelanza() {
        val source = source { throw CancellationException("cancelado") }

        assertThrows(CancellationException::class.java) { runBlocking { source.suggest("f-1", "texto", supportsTransfers = false) } }
    }

    // --- Transferencias entre familias (021, T-25) ---

    private fun withTransfer(transfer: String) = suggestionJson().dropLast(1) + ""","transfer":$transfer}"""

    @Test
    fun sugerirConOtraFamilia_loIndicaYLeeLaTransferencia() = runTest {
        val source = replying(
            HttpStatusCode.Created,
            withTransfer("""{"direction":"OUT","counterpartFamilyId":"f-2","issue":null}"""),
        )

        val result = source.suggest("f-1", "pasé 50 mil a Casa", supportsTransfers = true)

        assertEquals(SuggestedTransfer(TransferDirection.OUT, "f-2"), result.value().transfer)
        assertEquals(JsonPrimitive(true), requests.single().json()["supportsTransfers"])
    }

    @Test
    fun sugerirSinOtraFamilia_noEnviaElCampo() = runTest {
        val source = replying(HttpStatusCode.Created, withTransfer("null"))

        assertNull(source.suggest("f-1", "texto", supportsTransfers = false).value().transfer)
        assertFalse(requests.single().json().containsKey("supportsTransfers"))
    }

    @Test
    fun pendientes_leenElMotivoYOmitenUnSentidoDesconocido() = runTest {
        val body = "[" + listOf(
            withTransfer("""{"direction":"IN","counterpartFamilyId":null,"issue":"OTHER_CURRENCY"}"""),
            withTransfer("""{"direction":"OUT","counterpartFamilyId":null,"issue":"AMBIGUOUS_FAMILY"}"""),
            withTransfer("""{"direction":"OUT","counterpartFamilyId":null,"issue":"NUEVO"}"""),
            withTransfer("""{"direction":"BOTH","counterpartFamilyId":"f-2","issue":null}"""),
        ).joinToString(",") + "]"

        val transfers = replying(HttpStatusCode.OK, body).pending("f-1").value().map { it.transfer }

        assertEquals(
            listOf(
                SuggestedTransfer(TransferDirection.IN, null, TransferIssue.OTHER_CURRENCY),
                SuggestedTransfer(TransferDirection.OUT, null, TransferIssue.AMBIGUOUS_FAMILY),
                SuggestedTransfer(TransferDirection.OUT, null, TransferIssue.AMBIGUOUS_FAMILY),
            ),
            transfers,
        )
    }

    @Test
    fun confirmarTransferencia_enviaLasDosPartesYLeeLaRespuesta() = runTest {
        val source = replying(HttpStatusCode.Created, transferJson())

        val result = source.confirmTransfer("f-1", newTransfer)

        assertEquals("tr-1", result.value().id)
        assertEquals("f-2", result.value().own.transfer?.counterpartFamilyId)
        val request = requests.single()
        assertEquals("/families/f-1/suggestions/tr-1/confirm", request.url.encodedPath)
        assertEquals(
            Json.parseToJsonElement(
                """{"amount":50000,"currency":"CLP","categoryId":"c-1","tagId":"t-1",
                |"occurredOn":"2026-11-10T15:00:00Z","title":"Arriendo","paymentMethodId":"m-1","note":"nota",
                |"transfer":{"direction":"OUT","counterpartFamilyId":"f-2",
                |"counterpart":{"categoryId":"c-2","tagId":null,"paymentMethodId":"m-2"}}}""".trimMargin(),
            ),
            request.json(),
        )
    }

    @Test
    fun confirmarTransferencia_traduceSusFallos() = runTest {
        val cases = listOf(
            Triple(HttpStatusCode.Forbidden, error("FINANCIAL_TRACKING.COUNTERPART_FAMILY_NOT_ACCESSIBLE"),
                AiSuggestionFailure.Transfer(TransferFailure.CounterpartNotAccessible)),
            Triple(HttpStatusCode.Conflict, error("FINANCIAL_TRACKING.TRANSFER_ALREADY_EXISTS"),
                AiSuggestionFailure.Transfer(TransferFailure.AlreadyExists)),
            Triple(HttpStatusCode.BadRequest, error("FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE", """{"side":"COUNTERPART"}"""),
                AiSuggestionFailure.Transfer(TransferFailure.Side(TransferSide.COUNTERPART, MovementFailure.CategoryUnavailable))),
            Triple(HttpStatusCode.NotFound, error("AI_ASSISTANCE.SUGGESTION_NOT_FOUND"), AiSuggestionFailure.Gone),
            Triple(HttpStatusCode.BadRequest, error("AI_ASSISTANCE.TRANSFER_FROM_RECEIPT"), AiSuggestionFailure.InvalidData),
        )

        cases.forEach { (status, body, expected) ->
            assertEquals(body, expected, replying(status, body).confirmTransfer("f-1", newTransfer).failure())
        }
    }
}
