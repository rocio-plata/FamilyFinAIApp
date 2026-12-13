package com.rocioplata.familyfinaiapp.data.assistant

import com.rocioplata.familyfinaiapp.data.movements.MoneyDto
import com.rocioplata.familyfinaiapp.data.movements.movementTypeOf
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFact
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantTurn
import com.rocioplata.familyfinaiapp.domain.money.Money
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.timeout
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Preguntas al Asistente (contrato §3.7, `POST …/assistant/questions`). [client] es el cliente autenticado: añade el
 * Bearer y renueva la sesión por su cuenta. Nunca lanza por red o servidor; relanza la cancelación. Ni la pregunta ni
 * la respuesta se registran en ningún sitio.
 */
class AssistantRemoteDataSource(
    private val client: HttpClient,
    private val baseUrl: String,
) {
    /** [history] va del turno más antiguo al más reciente; vacío no se envía. */
    suspend fun ask(
        familyId: String,
        question: String,
        today: LocalDate,
        history: List<AssistantTurn>,
    ): AssistantResult<AssistantAnswer> {
        val body = buildJsonObject {
            put("question", question)
            put("today", today.toString())
            if (history.isNotEmpty()) {
                putJsonArray("history") {
                    history.forEach { turn ->
                        addJsonObject {
                            put("role", turn.role.name)
                            put("content", turn.content)
                        }
                    }
                }
            }
        }
        val response = try {
            client.post {
                url {
                    takeFrom(baseUrl.trimEnd('/'))
                    appendPathSegments("families", familyId, "assistant", "questions", encodeSlash = true)
                }
                contentType(ContentType.Application.Json)
                setBody(body)
                timeout {
                    connectTimeoutMillis = CONNECT_TIMEOUT_MS
                    requestTimeoutMillis = ASK_TIMEOUT_MS
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            // Incluye la espera agotada (`HttpRequestTimeoutException`).
            return AssistantResult.Failure(AssistantFailure.Network)
        } catch (e: Exception) {
            return AssistantResult.Failure(AssistantFailure.Unknown)
        }
        if (response.status != HttpStatusCode.OK) return AssistantResult.Failure(failureOf(response))
        val answer = try {
            response.body<AnswerDto>().toDomain()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return answer?.let { AssistantResult.Success(it) } ?: AssistantResult.Failure(AssistantFailure.InvalidData)
    }

    // Solo se interpretan `error` y, en la cuota agotada, `details.resetsAt`; `message` no se lee ni se registra.
    private suspend fun failureOf(response: HttpResponse): AssistantFailure {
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
                AssistantFailure.UsageLimit(error?.details?.resetsAt?.let(::parseInstant))
            code == "AI_ASSISTANCE.PROVIDER_UNAVAILABLE" || response.status == HttpStatusCode.ServiceUnavailable ->
                AssistantFailure.ProviderUnavailable
            code == "AI_ASSISTANCE.INVALID_QUESTION" || response.status == HttpStatusCode.BadRequest ->
                AssistantFailure.InvalidQuestion
            response.status == HttpStatusCode.Unauthorized -> AssistantFailure.Unauthorized
            response.status == HttpStatusCode.Forbidden -> AssistantFailure.InsufficientRole
            else -> AssistantFailure.Unknown
        }
    }

    private fun AnswerDto.toDomain(): AssistantAnswer? {
        if (answer.isBlank()) return null
        val mappedFacts = facts.map { it.toDomain() ?: return null }
        return AssistantAnswer(answer, mappedFacts, usage.toDomain() ?: return null)
    }

    private fun FactDto.toDomain(): AssistantFact? {
        return AssistantFact(
            label = label.takeIf { it.isNotBlank() } ?: return null,
            amount = amount.toMoney() ?: return null,
            limit = limit?.let { it.toMoney() ?: return null },
            // `null` o ausente es «sin porcentaje»; un número se lee como texto decimal, sin pasar por `Double`.
            percentage = when {
                percentage == null || percentage is JsonNull -> null
                percentage.isString -> return null
                else -> percentage.content.toBigDecimalOrNull() ?: return null
            },
            from = parseDate(from) ?: return null,
            to = parseDate(to) ?: return null,
            // Un tipo que la app no conoce no invalida la cifra: solo se muestra sin él.
            type = type?.let(::movementTypeOf),
            categoryId = categoryId,
            tagId = tagId,
            paymentMethodId = paymentMethodId,
            memberId = memberId,
        )
    }

    private fun MoneyDto.toMoney(): Money? = if (Money.isKnown(currency)) Money(amount, currency) else null

    private fun UsageDto.toDomain(): AiUsage? {
        if (limit < 0 || used < 0 || remaining < 0) return null
        return AiUsage(limit, used, remaining, parseInstant(resetsAt) ?: return null)
    }

    private fun parseInstant(value: String): Instant? = try {
        Instant.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }

    private fun parseDate(value: String): LocalDate? = try {
        LocalDate.parse(value)
    } catch (_: DateTimeParseException) {
        null
    }

    @Serializable
    private data class AnswerDto(val answer: String, val facts: List<FactDto> = emptyList(), val usage: UsageDto) {
        override fun toString(): String = "AnswerDto(facts=${facts.size})"
    }

    @Serializable
    private data class FactDto(
        val label: String,
        val amount: MoneyDto,
        val limit: MoneyDto? = null,
        val percentage: JsonPrimitive? = null,
        val from: String,
        val to: String,
        val type: String? = null,
        val categoryId: String? = null,
        val tagId: String? = null,
        val paymentMethodId: String? = null,
        val memberId: String? = null,
    ) {
        override fun toString(): String = "FactDto(from=$from, to=$to)"
    }

    @Serializable
    private data class UsageDto(val limit: Int, val used: Int, val remaining: Int, val resetsAt: String)

    @Serializable
    private data class ErrorDto(val error: String? = null, val details: ErrorDetailsDto? = null)

    @Serializable
    private data class ErrorDetailsDto(val resetsAt: String? = null)

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000L

        // El backend hace dos llamadas al proveedor de hasta 15 s cada una antes de responder 503; margen para la red.
        const val ASK_TIMEOUT_MS = 45_000L
    }
}
