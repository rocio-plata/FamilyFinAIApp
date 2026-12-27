package com.rocioplata.familyfinaiapp.data.transfers

import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideInput
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")

// 2026-11-16 15:00 UTC = 12:00 en Santiago (verano, UTC-3).
internal val fixedDates =
    MovementDates(Clock.fixed(Instant.parse("2026-11-16T15:00:00.123456Z"), ZoneId.of("America/Santiago")))

internal fun mockClient(
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
) = HttpClient(MockEngine(handler)) {
    install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    install(HttpTimeout)
    install(SessionAuth) { accessToken = { "tok" } }
}

internal val newTransfer = NewTransfer(
    id = "tr-1",
    direction = TransferDirection.OUT,
    counterpartFamilyId = "f-2",
    amount = Money(50_000, "CLP"),
    title = "Arriendo",
    note = "nota",
    date = LocalDate.of(2026, 11, 10),
    own = TransferSideInput("c-1", "t-1", "m-1"),
    counterpart = TransferSideInput("c-2", null, "m-2"),
)

/** Respuesta del backend para [newTransfer], con los datos comunes que se pidan. */
internal fun transferJson(
    amount: Long = 50_000,
    occurredOn: String = "2026-11-10T15:00:00.000Z",
    linkId: String = "tr-1",
): String {
    fun part(id: String, family: String, type: String, category: String, tag: String, method: String, direction: String, other: String) =
        """{"id":"$id","familyId":"$family","recordedBy":"u-1","type":"$type",
        |"amount":{"amount":$amount,"currency":"CLP"},"categoryId":"$category","tagId":$tag,"paymentMethodId":"$method",
        |"title":"Arriendo","note":"nota","occurredOn":"$occurredOn","createdAt":"2026-11-10T15:05:00.000Z",
        |"transfer":{"id":"$linkId","direction":"$direction","counterpartFamilyName":"Familia $other",
        |"counterpartFamilyId":"$other","linked":true,"canManage":true}}""".trimMargin()
    return """{"id":"tr-1",
        |"own":${part("i-1", "f-1", "EXPENSE", "c-1", "\"t-1\"", "m-1", "OUT", "f-2")},
        |"counterpart":${part("i-2", "f-2", "INCOME", "c-2", "null", "m-2", "IN", "f-1")}}""".trimMargin()
}
