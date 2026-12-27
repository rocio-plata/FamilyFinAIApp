package com.rocioplata.familyfinaiapp.data.transfers

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.CategoryChange
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NoteUpdate
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.movements.TransferLink
import com.rocioplata.familyfinaiapp.domain.transfers.TransferChanges
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideChange
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

class TransfersRemoteDataSourceTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun source(status: HttpStatusCode, body: String = "") = TransfersRemoteDataSource(
        mockClient { requests += it; respond(body, status, jsonHeaders) }, "http://localhost:3000", fixedDates,
    )

    private fun throwing(error: Throwable) =
        TransfersRemoteDataSource(mockClient { throw error }, "http://localhost:3000", fixedDates)

    private fun sentJson() = Json.parseToJsonElement((requests.single().body as TextContent).text)

    private fun <T> TransferResult<T>.failure() = (this as TransferResult.Failure).failure

    private fun <T> TransferResult<T>.value() = (this as TransferResult.Success).value

    private fun errorBody(code: String, side: String? = null) =
        """{"error":"$code","message":"no se lee"${side?.let { ""","details":{"side":"$it"}""" } ?: ""}}"""

    @Test
    fun crear_enviaElCuerpoCompletoYLeeLasDosPartes() = runTest {
        val transfer = source(HttpStatusCode.Created, transferJson()).create("f-1", newTransfer).value()

        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/families/f-1/transfers", request.url.encodedPath)
        assertEquals("Bearer tok", request.headers[HttpHeaders.Authorization])
        assertEquals(
            Json.parseToJsonElement(
                """{"id":"tr-1","direction":"OUT","counterpartFamilyId":"f-2","amount":50000,"currency":"CLP",
                |"title":"Arriendo","note":"nota","occurredOn":"2026-11-10T15:00:00Z",
                |"own":{"categoryId":"c-1","tagId":"t-1","paymentMethodId":"m-1"},
                |"counterpart":{"categoryId":"c-2","tagId":null,"paymentMethodId":"m-2"}}""".trimMargin(),
            ),
            sentJson(),
        )
        assertEquals(
            Movement(
                id = "i-1",
                type = MovementType.EXPENSE,
                amount = Money(50_000, "CLP"),
                categoryId = "c-1",
                tagId = "t-1",
                paymentMethodId = "m-1",
                title = "Arriendo",
                note = "nota",
                date = LocalDate.of(2026, 11, 10),
                recordedBy = "u-1",
                createdAt = Instant.parse("2026-11-10T15:05:00Z"),
                transfer = TransferLink("tr-1", TransferDirection.OUT, "Familia f-2", "f-2", linked = true, canManage = true),
            ),
            transfer.own,
        )
        assertEquals("i-2", transfer.counterpart.id)
        assertEquals(MovementType.INCOME, transfer.counterpart.type)
        assertEquals(TransferDirection.IN, transfer.counterpart.transfer?.direction)
    }

    @Test
    fun crear_deHoySinNota_enviaElInstanteActualYOmiteLaNota() = runTest {
        source(HttpStatusCode.Created, transferJson())
            .create("f-1", newTransfer.copy(note = null, date = LocalDate.of(2026, 11, 16)))

        val sent = sentJson().toString()
        assertFalse(sent.contains("\"note\""))
        assertEquals(true, sent.contains("\"occurredOn\":\"2026-11-16T15:00:00.123Z\""))
    }

    @Test
    fun leer_pideLaTransferenciaDeLaFamilia() = runTest {
        val transfer = source(HttpStatusCode.OK, transferJson()).transfer("f-1", "tr-1").value()

        assertEquals(HttpMethod.Get, requests.single().method)
        assertEquals("/families/f-1/transfers/tr-1", requests.single().url.encodedPath)
        assertEquals("tr-1", transfer.id)
    }

    @Test
    fun editar_datosComunes_enviaSoloLoModificado() = runTest {
        val changes = TransferChanges(
            amount = Money(70_000, "CLP"),
            title = "Otro",
            note = NoteUpdate.Remove,
            date = LocalDate.of(2026, 11, 9),
        )

        source(HttpStatusCode.OK, transferJson()).update("f-1", "tr-1", changes).value()

        assertEquals(HttpMethod.Patch, requests.single().method)
        assertEquals("/families/f-1/transfers/tr-1", requests.single().url.encodedPath)
        assertEquals(
            Json.parseToJsonElement(
                """{"amount":70000,"currency":"CLP","title":"Otro","note":null,"occurredOn":"2026-11-09T15:00:00Z"}""",
            ),
            sentJson(),
        )
    }

    @Test
    fun editar_cadaLado_enviaCategoriaConEtiquetaOSoloElMedio() = runTest {
        val changes = TransferChanges(
            note = NoteUpdate.Set("nueva"),
            own = TransferSideChange(category = CategoryChange("c-9", null)),
            counterpart = TransferSideChange(paymentMethodId = "m-9"),
        )

        source(HttpStatusCode.OK, transferJson()).update("f-1", "tr-1", changes).value()

        assertEquals(
            Json.parseToJsonElement(
                """{"note":"nueva","own":{"categoryId":"c-9","tagId":null},"counterpart":{"paymentMethodId":"m-9"}}""",
            ),
            sentJson(),
        )
    }

    @Test
    fun eliminar_noEnviaCuerpoNiContentType() = runTest {
        val result = source(HttpStatusCode.NoContent).delete("f-1", "tr-1")

        assertEquals(TransferResult.Success(Unit), result)
        assertEquals(HttpMethod.Delete, requests.single().method)
        assertEquals("/families/f-1/transfers/tr-1", requests.single().url.encodedPath)
        assertNull(requests.single().body.contentType)
    }

    @Test
    fun codigosPropios_seDistinguenAunqueElEstadoSea403() = runTest {
        val cases = listOf(
            Triple(HttpStatusCode.Conflict, "TRANSFER_ALREADY_EXISTS", TransferFailure.AlreadyExists),
            Triple(HttpStatusCode.Forbidden, "COUNTERPART_FAMILY_NOT_ACCESSIBLE", TransferFailure.CounterpartNotAccessible),
            Triple(HttpStatusCode.Forbidden, "TRANSFER_NOT_MANAGEABLE", TransferFailure.NotManageable),
            Triple(HttpStatusCode.NotFound, "TRANSFER_NOT_FOUND", TransferFailure.NotFound),
        )
        for ((status, code, expected) in cases) {
            for (prefix in listOf("FINANCIAL_TRACKING", "FINANCIAL")) {
                val source = source(status, errorBody("$prefix.$code"))
                assertEquals(code, expected, source.create("f-1", newTransfer).failure())
                assertEquals(code, expected, source.delete("f-1", "tr-1").failure())
            }
        }
    }

    @Test
    fun fallosDeUnLado_indicanSuFamilia() = runTest {
        val cases = listOf(
            Triple(HttpStatusCode.NotFound, "FINANCIAL_TRACKING.CATEGORY_NOT_FOUND", MovementFailure.CategoryUnavailable),
            Triple(HttpStatusCode.BadRequest, "FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE", MovementFailure.CategoryUnavailable),
            Triple(HttpStatusCode.BadRequest, "FINANCIAL_TRACKING.TAG_NOT_ACTIVE", MovementFailure.TagUnavailable),
            Triple(HttpStatusCode.NotFound, "FINANCIAL_TRACKING.PAYMENT_METHOD_NOT_FOUND", MovementFailure.PaymentMethodUnavailable),
            Triple(HttpStatusCode.BadRequest, "FINANCIAL_TRACKING.TRANSFER_CATEGORY_TYPE_MISMATCH", MovementFailure.TypeMismatch),
            Triple(HttpStatusCode.Conflict, "SHARED.CURRENCY_MISMATCH", MovementFailure.CurrencyMismatch),
        )
        for ((status, code, expected) in cases) {
            for (side in TransferSide.entries) {
                val result = source(status, errorBody(code, side.name)).create("f-1", newTransfer)
                assertEquals(code, TransferFailure.Side(side, expected), result.failure())
            }
        }
    }

    @Test
    fun demasFallos_sonLosDeUnMovimiento() = runTest {
        val cases = listOf(
            Triple(HttpStatusCode.BadRequest, errorBody("FINANCIAL_TRACKING.FUTURE_TRANSACTION_DATE"), MovementFailure.FutureDate),
            Triple(HttpStatusCode.BadRequest, errorBody("HTTP.INVALID_REQUEST_BODY"), MovementFailure.InvalidData),
            Triple(HttpStatusCode.Forbidden, errorBody("FAMILY.NOT_A_MEMBER"), MovementFailure.NotAllowed),
            Triple(HttpStatusCode.Unauthorized, "", MovementFailure.Unauthorized),
            Triple(HttpStatusCode.InternalServerError, "", MovementFailure.Unknown),
            Triple(
                HttpStatusCode.NotFound,
                errorBody("FINANCIAL_TRACKING.CATEGORY_NOT_FOUND", "OTRO"),
                MovementFailure.CategoryUnavailable,
            ),
        )
        for ((status, body, expected) in cases) {
            assertEquals(TransferFailure.Movement(expected), source(status, body).create("f-1", newTransfer).failure())
        }
    }

    @Test
    fun respuestaIlegibleODeOtraTransferencia_esInvalidData() = runTest {
        for (body in listOf("{}", "no es json", transferJson(linkId = "otra"))) {
            assertEquals(
                TransferFailure.Movement(MovementFailure.InvalidData),
                source(HttpStatusCode.OK, body).transfer("f-1", "tr-1").failure(),
            )
        }
    }

    @Test
    fun sinRed_esNetworkYLaCancelacionSeRelanza() {
        runBlocking {
            assertEquals(
                TransferFailure.Movement(MovementFailure.Network),
                throwing(IOException("sin red")).create("f-1", newTransfer).failure(),
            )
        }
        assertThrows(CancellationException::class.java) {
            runBlocking { throwing(CancellationException("cancelado")).delete("f-1", "tr-1") }
        }
    }

    @Test
    fun losTextosDeDepuracion_noRevelanDatos() = runTest {
        val transfer = source(HttpStatusCode.OK, transferJson()).transfer("f-1", "tr-1").value()
        val changes = TransferChanges(title = "Arriendo", amount = Money(50_000, "CLP"))

        for (text in listOf("$newTransfer", "$transfer", "$changes", "${transfer.own.transfer}")) {
            for (secret in listOf("Arriendo", "nota", "50000", "Familia f-2")) {
                assertFalse("$secret en $text", text.contains(secret))
            }
        }
    }

    @Test
    fun ultima_enviaLaOtraFamiliaYElSentido() = runTest {
        val transfer = source(HttpStatusCode.OK, transferJson()).latest("f-1", "f-2", TransferDirection.OUT).value()

        assertEquals("tr-1", transfer?.id)
        val url = requests.single().url
        assertEquals("/families/f-1/transfers/latest", url.encodedPath)
        assertEquals("f-2", url.parameters["counterpartFamilyId"])
        assertEquals("OUT", url.parameters["direction"])
    }

    @Test
    fun ultima_sinNinguna_esNulaYNoUnFallo() = runTest {
        assertNull(source(HttpStatusCode.NoContent).latest("f-1", "f-2", TransferDirection.IN).value())
    }

    @Test
    fun ultima_sinAccesoALaOtraFamilia() = runTest {
        val source = source(HttpStatusCode.Forbidden, errorBody("FINANCIAL_TRACKING.COUNTERPART_FAMILY_NOT_ACCESSIBLE"))

        assertEquals(TransferFailure.CounterpartNotAccessible, source.latest("f-1", "f-2", TransferDirection.OUT).failure())
    }
}
