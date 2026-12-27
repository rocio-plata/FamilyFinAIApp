package com.rocioplata.familyfinaiapp.data.transfers

import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.NoteUpdate
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferChanges
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideChange
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.IOException
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Llamadas de transferencias entre familias (contrato §3.4.4). [client] es el cliente autenticado: añade el Bearer y
 * renueva la sesión por su cuenta. [dates] convierte entre días e instantes como en los movimientos. Nunca lanza por
 * red o servidor; relanza la cancelación.
 */
class TransfersRemoteDataSource(
    private val client: HttpClient,
    private val baseUrl: String,
    private val dates: MovementDates,
) {
    suspend fun create(familyId: String, transfer: NewTransfer): TransferResult<Transfer> {
        val body = buildJsonObject {
            put("id", transfer.id)
            put("direction", transfer.direction.name)
            put("counterpartFamilyId", transfer.counterpartFamilyId)
            put("amount", transfer.amount.amountMinor)
            put("currency", transfer.amount.currency)
            put("title", transfer.title)
            transfer.note?.let { put("note", it) }
            put("occurredOn", instantOf(transfer.date))
            putSide("own", transfer.own)
            putSide("counterpart", transfer.counterpart)
        }
        return sendForTransfer(HttpStatusCode.Created) {
            client.post { transfersUrl(familyId); jsonBody(body) }
        }
    }

    suspend fun transfer(familyId: String, transferId: String): TransferResult<Transfer> =
        sendForTransfer(HttpStatusCode.OK) {
            client.get { transfersUrl(familyId, transferId); applyTimeouts() }
        }

    /** La última igual; el backend responde `204` si no hay ninguna. */
    suspend fun latest(
        familyId: String,
        counterpartFamilyId: String,
        direction: TransferDirection,
    ): TransferResult<Transfer?> {
        val call = call(HttpStatusCode.OK, HttpStatusCode.NoContent) {
            client.get {
                transfersUrl(familyId, "latest")
                parameter("counterpartFamilyId", counterpartFamilyId)
                parameter("direction", direction.name)
                applyTimeouts()
            }
        }
        return when (call) {
            is TransferResult.Failure -> call
            is TransferResult.Success ->
                if (call.value.status == HttpStatusCode.NoContent) TransferResult.Success(null) else parse(call.value)
        }
    }

    /** Envía solo lo modificado; la categoría y su etiqueta van siempre juntas (`tagId: null` la quita). */
    suspend fun update(familyId: String, transferId: String, changes: TransferChanges): TransferResult<Transfer> {
        require(!changes.isEmpty) { "Una edición sin cambios no se envía al backend" }
        val body = buildJsonObject {
            changes.amount?.let {
                put("amount", it.amountMinor)
                put("currency", it.currency)
            }
            changes.title?.let { put("title", it) }
            when (val note = changes.note) {
                NoteUpdate.Unchanged -> Unit
                NoteUpdate.Remove -> put("note", JsonNull)
                is NoteUpdate.Set -> put("note", note.text)
            }
            changes.date?.let { put("occurredOn", instantOf(it)) }
            putSideChange("own", changes.own)
            putSideChange("counterpart", changes.counterpart)
        }
        return sendForTransfer(HttpStatusCode.OK) {
            client.patch { transfersUrl(familyId, transferId); jsonBody(body) }
        }
    }

    /** Sin cuerpo ni `Content-Type`: el backend rechaza un `DELETE` con tipo JSON y cuerpo vacío. */
    suspend fun delete(familyId: String, transferId: String): TransferResult<Unit> {
        val call = call(HttpStatusCode.NoContent) {
            client.delete { transfersUrl(familyId, transferId); applyTimeouts() }
        }
        return when (call) {
            is TransferResult.Failure -> call
            is TransferResult.Success -> TransferResult.Success(Unit)
        }
    }

    private fun JsonObjectBuilder.putSideChange(name: String, change: TransferSideChange) {
        if (change.isEmpty) return
        putJsonObject(name) {
            change.category?.let {
                put("categoryId", it.categoryId)
                put("tagId", it.tagId)
            }
            change.paymentMethodId?.let { put("paymentMethodId", it) }
        }
    }

    // Milisegundos y `Z`, como en los movimientos.
    private fun instantOf(day: LocalDate): String =
        dates.instantToSend(day).truncatedTo(ChronoUnit.MILLIS).toString()

    private fun HttpRequestBuilder.jsonBody(body: JsonObject) {
        contentType(ContentType.Application.Json)
        setBody(body)
        applyTimeouts()
    }

    private fun HttpRequestBuilder.transfersUrl(familyId: String, vararg more: String) {
        url {
            takeFrom(baseUrl.trimEnd('/'))
            appendPathSegments("families", familyId, "transfers", *more, encodeSlash = true)
        }
    }

    private fun HttpRequestBuilder.applyTimeouts() {
        timeout {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

    private suspend inline fun sendForTransfer(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
    ): TransferResult<Transfer> {
        val response = when (val call = call(expected, request = request)) {
            is TransferResult.Failure -> return call
            is TransferResult.Success -> call.value
        }
        return parse(response)
    }

    private suspend fun parse(response: HttpResponse): TransferResult<Transfer> {
        val transfer = try {
            response.body<TransferDto>().toDomain(dates)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return transfer?.let { TransferResult.Success(it) } ?: failure(MovementFailure.InvalidData)
    }

    private suspend inline fun call(
        vararg expected: HttpStatusCode,
        request: () -> HttpResponse,
    ): TransferResult<HttpResponse> {
        val response = try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return failure(MovementFailure.Network)
        } catch (e: Exception) {
            return failure(MovementFailure.Unknown)
        }
        return if (response.status in expected) {
            TransferResult.Success(response)
        } else {
            TransferResult.Failure(failureOf(response))
        }
    }

    private fun failure(failure: MovementFailure) = TransferResult.Failure(TransferFailure.Movement(failure))

    // Solo se interpretan `error` y `details.side`; `message` no se lee ni se registra.
    private suspend fun failureOf(response: HttpResponse): TransferFailure {
        val error = try {
            response.body<ErrorDto>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return transferFailureOf(response.status, error?.error, error?.details?.side)
    }

    @Serializable
    private data class ErrorDto(val error: String? = null, val details: ErrorDetailsDto? = null)

    @Serializable
    private data class ErrorDetailsDto(val side: String? = null)

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val REQUEST_TIMEOUT_MS = 15_000L
    }
}
