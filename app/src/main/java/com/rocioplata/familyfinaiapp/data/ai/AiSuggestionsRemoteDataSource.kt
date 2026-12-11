package com.rocioplata.familyfinaiapp.data.ai

import com.rocioplata.familyfinaiapp.data.movements.MoneyDto
import com.rocioplata.familyfinaiapp.data.movements.MovementDto
import com.rocioplata.familyfinaiapp.data.movements.movementFailureOf
import com.rocioplata.familyfinaiapp.data.movements.movementTypeOf
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.appendPathSegments
import io.ktor.http.contentType
import io.ktor.http.takeFrom
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit

/**
 * Llamadas del asistente de IA (contrato §3.7). [client] es el cliente autenticado: añade el Bearer y renueva la
 * sesión por su cuenta. [dates] convierte entre días e instantes como en los movimientos. Nunca lanza por red o
 * servidor; relanza la cancelación. El texto de la persona no se registra en ningún sitio.
 */
class AiSuggestionsRemoteDataSource(
    private val client: HttpClient,
    private val baseUrl: String,
    private val dates: MovementDates,
) {
    suspend fun usage(familyId: String): AiSuggestionResult<AiUsage> =
        send(HttpStatusCode.OK, request = {
            client.get { familyUrl(familyId, "ai-usage"); applyTimeouts(REQUEST_TIMEOUT_MS) }
        }) { dto: UsageDto -> dto.toDomain()?.let { AiSuggestionResult.Success(it) } ?: invalidData() }

    /** Pendientes de la persona, de texto y de recibo (RF-08 de la 017); las de otro origen o mal formadas se omiten. */
    suspend fun pending(familyId: String): AiSuggestionResult<List<AiSuggestion>> =
        send(HttpStatusCode.OK, request = {
            client.get { familyUrl(familyId, "suggestions"); applyTimeouts(REQUEST_TIMEOUT_MS) }
        }) { dtos: List<SuggestionDto> -> AiSuggestionResult.Success(dtos.mapNotNull { it.toDomain() }) }

    /** La IA puede tardar más que el resto de llamadas: tiene su propio tiempo máximo. */
    suspend fun suggest(familyId: String, text: String): AiSuggestionResult<AiSuggestion> {
        val body = buildJsonObject { put("rawText", text) }
        return send(HttpStatusCode.Created, request = {
            client.post { familyUrl(familyId, "suggestions", "text"); jsonBody(body, SUGGEST_TIMEOUT_MS) }
        }) { dto: SuggestionDto ->
            dto.takeIf { it.source == SOURCE_TEXT }?.toDomain()?.let { AiSuggestionResult.Success(it) } ?: invalidData()
        }
    }

    /**
     * Envía la foto ya preparada (RF-03 de la 017) en el campo `file`, como JPEG y con un nombre genérico: el nombre
     * original no sale del dispositivo. Leer un recibo tarda más que un texto: tiene su propio tiempo máximo.
     */
    suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> {
        val body = MultiPartFormDataContent(
            formData {
                append(
                    RECEIPT_FIELD,
                    image.bytes,
                    Headers.build {
                        append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                        append(HttpHeaders.ContentDisposition, "filename=\"$RECEIPT_FILE_NAME\"")
                    },
                )
            },
        )
        return send(HttpStatusCode.Created, request = {
            client.post {
                familyUrl(familyId, "suggestions", "receipt")
                setBody(body)
                applyTimeouts(RECEIPT_TIMEOUT_MS)
            }
        }) { dto: SuggestionDto ->
            dto.takeIf { it.source == SOURCE_RECEIPT }?.toDomain()?.let { AiSuggestionResult.Success(it) }
                ?: invalidData()
        }
    }

    /**
     * Confirma con todos los valores revisados (RF-07): `tagId` nulo se envía como `null` explícito para no heredar
     * la etiqueta propuesta y `note` solo si hay. La respuesta no trae `recordedBy`: lo pone quien llama.
     */
    suspend fun confirm(
        familyId: String,
        suggestionId: String,
        movement: NewMovement,
        recordedBy: String,
    ): AiSuggestionResult<Movement> {
        val body = buildJsonObject {
            put("amount", movement.amount.amountMinor)
            put("currency", movement.amount.currency)
            put("categoryId", movement.categoryId)
            if (movement.tagId == null) put("tagId", JsonNull) else put("tagId", movement.tagId)
            put("occurredOn", dates.instantToSend(movement.date).truncatedTo(ChronoUnit.MILLIS).toString())
            put("title", movement.title)
            put("paymentMethodId", movement.paymentMethodId)
            movement.note?.takeIf { it.isNotBlank() }?.let { put("note", it) }
        }
        return send(HttpStatusCode.Created, request = {
            client.post {
                familyUrl(familyId, "suggestions", suggestionId, "confirm")
                jsonBody(body, REQUEST_TIMEOUT_MS)
            }
        }) { dto: MovementDto ->
            dto.toDomain(dates, recordedByIfMissing = recordedBy)?.let { AiSuggestionResult.Success(it) }
                ?: invalidData()
        }
    }

    /** Sin cuerpo ni `Content-Type`: el backend rechaza un `application/json` vacío. */
    suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit> =
        when (val call = call(HttpStatusCode.NoContent) {
            client.delete { familyUrl(familyId, "suggestions", suggestionId); applyTimeouts(REQUEST_TIMEOUT_MS) }
        }) {
            is AiSuggestionResult.Failure -> call
            is AiSuggestionResult.Success -> AiSuggestionResult.Success(Unit)
        }

    private fun HttpRequestBuilder.jsonBody(body: JsonObject, requestTimeout: Long) {
        contentType(ContentType.Application.Json)
        setBody(body)
        applyTimeouts(requestTimeout)
    }

    private fun HttpRequestBuilder.familyUrl(familyId: String, vararg more: String) {
        url {
            takeFrom(baseUrl.trimEnd('/'))
            appendPathSegments("families", familyId, *more, encodeSlash = true)
        }
    }

    private fun HttpRequestBuilder.applyTimeouts(requestTimeout: Long) {
        timeout {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = requestTimeout
        }
    }

    private fun invalidData() = AiSuggestionResult.Failure(AiSuggestionFailure.InvalidData)

    private suspend inline fun <reified D, T> send(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
        map: (D) -> AiSuggestionResult<T>,
    ): AiSuggestionResult<T> {
        val response = when (val call = call(expected, request)) {
            is AiSuggestionResult.Failure -> return call
            is AiSuggestionResult.Success -> call.value
        }
        return try {
            map(response.body<D>())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            invalidData()
        }
    }

    private suspend inline fun call(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
    ): AiSuggestionResult<HttpResponse> {
        val response = try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return AiSuggestionResult.Failure(AiSuggestionFailure.Network)
        } catch (e: Exception) {
            return AiSuggestionResult.Failure(AiSuggestionFailure.Unknown)
        }
        return if (response.status == expected) {
            AiSuggestionResult.Success(response)
        } else {
            AiSuggestionResult.Failure(failureOf(response))
        }
    }

    // Solo se interpretan `error` y, en la cuota agotada, `details.resetsAt`; `message` no se lee ni se registra.
    // Lo que no es de IA son fallos del alta del movimiento al confirmar, que ya traduce la 007.
    private suspend fun failureOf(response: HttpResponse): AiSuggestionFailure {
        val error = try {
            response.body<ErrorDto>()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val code = error?.error
        return when {
            code == "AI_ASSISTANCE.USAGE_LIMIT_EXCEEDED" || response.status == HttpStatusCode.TooManyRequests ->
                AiSuggestionFailure.UsageLimit(error?.details?.resetsAt?.let(::parseInstant))
            code == "AI_ASSISTANCE.PROVIDER_UNAVAILABLE" || response.status == HttpStatusCode.ServiceUnavailable ->
                AiSuggestionFailure.ProviderUnavailable
            code == "AI_ASSISTANCE.UNPARSEABLE_TEXT" -> AiSuggestionFailure.Unparseable
            code == "AI_ASSISTANCE.UNREADABLE_RECEIPT" -> AiSuggestionFailure.UnreadableReceipt
            code == "AI_ASSISTANCE.UNSUPPORTED_IMAGE_TYPE" || response.status == HttpStatusCode.PayloadTooLarge ->
                AiSuggestionFailure.UnsupportedImage
            code in GONE_CODES -> AiSuggestionFailure.Gone
            code == "AI_ASSISTANCE.CATEGORY_REQUIRED" -> AiSuggestionFailure.CategoryRequired
            response.status == HttpStatusCode.Unauthorized -> AiSuggestionFailure.Unauthorized
            code.isMovementCode() || response.status == HttpStatusCode.Forbidden ->
                AiSuggestionFailure.Movement(movementFailureOf(response.status, code))
            response.status == HttpStatusCode.BadRequest -> AiSuggestionFailure.InvalidData
            else -> AiSuggestionFailure.Unknown
        }
    }

    private fun String?.isMovementCode(): Boolean =
        this != null && MOVEMENT_PREFIXES.any { startsWith(it) }

    private fun SuggestionDto.toDomain(): AiSuggestion? {
        val suggestionInput = inputOf() ?: return null
        val suggestedType = movementTypeOf(type) ?: return null
        if (id.isBlank() || amount.amount < 0 || !Money.isKnown(amount.currency)) return null
        if (confidence !in 0.0..1.0) return null
        val occurred = parseInstant(occurredOn) ?: return null
        val expires = parseInstant(expiresAt) ?: return null
        return AiSuggestion(
            id = id,
            type = suggestedType,
            amount = Money(amount.amount, amount.currency),
            categoryId = categoryId,
            tagId = tagId,
            date = dates.dayOf(occurred),
            title = title?.takeIf { it.isNotBlank() },
            confidence = confidence,
            expiresAt = expires,
            input = suggestionInput,
        )
    }

    /** Texto con `rawInput`; recibo con su comercio (o el concepto, o «Comercio desconocido» como el backend). */
    private fun SuggestionDto.inputOf(): SuggestionInput? = when (source) {
        SOURCE_TEXT -> rawInput?.let(SuggestionInput::Text)
        SOURCE_RECEIPT -> SuggestionInput.Receipt(
            merchantName?.takeIf { it.isNotBlank() } ?: title?.takeIf { it.isNotBlank() } ?: UNKNOWN_MERCHANT,
        )
        else -> null
    }

    private fun UsageDto.toDomain(): AiUsage? {
        if (limit < 0 || used < 0 || remaining < 0) return null
        return AiUsage(limit, used, remaining, parseInstant(resetsAt) ?: return null)
    }

    private fun parseInstant(value: String): Instant? = try {
        Instant.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }

    @Serializable
    private data class SuggestionDto(
        val id: String,
        val source: String,
        val type: String,
        val amount: MoneyDto,
        val categoryId: String? = null,
        val tagId: String? = null,
        val occurredOn: String,
        val title: String? = null,
        val confidence: Double,
        val expiresAt: String,
        val rawInput: String? = null,
        val merchantName: String? = null,
    ) {
        override fun toString(): String = "SuggestionDto(id=$id)"
    }

    @Serializable
    private data class UsageDto(val limit: Int, val used: Int, val remaining: Int, val resetsAt: String)

    @Serializable
    private data class ErrorDto(val error: String? = null, val details: ErrorDetailsDto? = null)

    @Serializable
    private data class ErrorDetailsDto(val resetsAt: String? = null)

    private companion object {
        const val SOURCE_TEXT = "TEXT"
        const val SOURCE_RECEIPT = "RECEIPT"

        // El mismo texto que pone el backend cuando la IA no reconoce el comercio.
        const val UNKNOWN_MERCHANT = "Comercio desconocido"
        val MOVEMENT_PREFIXES = listOf("FINANCIAL_TRACKING.", "FINANCIAL.", "SHARED.")
        val GONE_CODES = setOf(
            "AI_ASSISTANCE.SUGGESTION_EXPIRED",
            "AI_ASSISTANCE.SUGGESTION_NOT_PENDING",
            "AI_ASSISTANCE.SUGGESTION_NOT_FOUND",
        )
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val REQUEST_TIMEOUT_MS = 15_000L

        // El backend espera al proveedor de IA hasta 15 s antes de responder 503; se deja margen para la red.
        const val SUGGEST_TIMEOUT_MS = 30_000L

        // El backend espera al proveedor de recibos hasta 30 s; la subida de la imagen suma tiempo.
        const val RECEIPT_TIMEOUT_MS = 60_000L
        const val RECEIPT_FIELD = "file"
        const val RECEIPT_FILE_NAME = "receipt.jpg"
    }
}
