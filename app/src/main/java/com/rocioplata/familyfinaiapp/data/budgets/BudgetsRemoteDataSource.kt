package com.rocioplata.familyfinaiapp.data.budgets

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.money.Money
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.IOException
import java.time.YearMonth
import java.time.format.DateTimeParseException

/**
 * Llamadas de presupuestos (contrato §3.5). [client] es el cliente autenticado: añade el Bearer y renueva la sesión
 * por su cuenta. Nunca lanza por red o servidor; relanza la cancelación.
 */
class BudgetsRemoteDataSource(
    private val client: HttpClient,
    private val baseUrl: String,
) {
    /** Los presupuestos de [month], también los de categorías archivadas; el backend no garantiza el orden. */
    suspend fun budgets(familyId: String, month: YearMonth): BudgetResult<List<Budget>> =
        send(HttpStatusCode.OK, request = {
            client.get {
                budgetsUrl(familyId)
                parameter("period", month.toString())
                applyTimeouts()
            }
        }) { dtos: List<BudgetDto> -> toDomain(dtos, month)?.let { BudgetResult.Success(it) } ?: invalidData() }

    suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> {
        val body = buildJsonObject {
            put("categoryId", budget.categoryId)
            put("period", budget.month.toString())
            put("amount", budget.limit.amountMinor)
            put("currency", budget.limit.currency)
        }
        return send(HttpStatusCode.Created, request = {
            client.post { budgetsUrl(familyId); jsonBody(body) }
        }) { dto: BudgetDto -> dto.toDomain()?.let { BudgetResult.Success(it) } ?: invalidData() }
    }

    suspend fun changeLimit(familyId: String, budgetId: String, limit: Money): BudgetResult<Budget> {
        val body = buildJsonObject {
            put("amount", limit.amountMinor)
            put("currency", limit.currency)
        }
        return send(HttpStatusCode.OK, request = {
            client.patch { budgetsUrl(familyId, budgetId); jsonBody(body) }
        }) { dto: BudgetDto -> dto.toDomain()?.let { BudgetResult.Success(it) } ?: invalidData() }
    }

    /** Sin cuerpo ni `Content-Type`: el backend rechaza un `application/json` vacío. */
    suspend fun deleteBudget(familyId: String, budgetId: String): BudgetResult<Unit> =
        when (val call = call(HttpStatusCode.NoContent) {
            client.delete { budgetsUrl(familyId, budgetId); applyTimeouts() }
        }) {
            is BudgetResult.Failure -> call
            is BudgetResult.Success -> BudgetResult.Success(Unit)
        }

    suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> {
        val body = buildJsonObject { put("period", month.toString()) }
        return send(HttpStatusCode.Created, request = {
            client.post { budgetsUrl(familyId, "copy-previous"); jsonBody(body) }
        }) { dto: CopyDto ->
            val budgets = toDomain(dto.budgets, month)
            if (budgets == null || dto.omittedArchivedCount < 0) {
                invalidData()
            } else {
                BudgetResult.Success(BudgetsCopy(budgets, dto.omittedArchivedCount))
            }
        }
    }

    private fun HttpRequestBuilder.jsonBody(body: JsonObject) {
        contentType(ContentType.Application.Json)
        setBody(body)
        applyTimeouts()
    }

    private fun HttpRequestBuilder.budgetsUrl(familyId: String, vararg more: String) {
        url {
            takeFrom(baseUrl.trimEnd('/'))
            appendPathSegments("families", familyId, "budgets", *more, encodeSlash = true)
        }
    }

    private fun HttpRequestBuilder.applyTimeouts() {
        timeout {
            connectTimeoutMillis = CONNECT_TIMEOUT_MS
            requestTimeoutMillis = REQUEST_TIMEOUT_MS
        }
    }

    private fun invalidData() = BudgetResult.Failure(BudgetFailure.InvalidData)

    private suspend inline fun <reified D, T> send(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
        map: (D) -> BudgetResult<T>,
    ): BudgetResult<T> {
        val response = when (val call = call(expected, request)) {
            is BudgetResult.Failure -> return call
            is BudgetResult.Success -> call.value
        }
        return try {
            map(response.body<D>())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BudgetResult.Failure(BudgetFailure.InvalidData)
        }
    }

    private suspend inline fun call(
        expected: HttpStatusCode,
        request: () -> HttpResponse,
    ): BudgetResult<HttpResponse> {
        val response = try {
            request()
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return BudgetResult.Failure(BudgetFailure.Network)
        } catch (e: Exception) {
            return BudgetResult.Failure(BudgetFailure.Unknown)
        }
        return if (response.status == expected) {
            BudgetResult.Success(response)
        } else {
            BudgetResult.Failure(failureOf(response))
        }
    }

    // Solo se interpreta `error`; `message` no se lee ni se registra.
    private suspend fun failureOf(response: HttpResponse): BudgetFailure {
        val code = try {
            response.body<ErrorDto>().error
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return when {
            response.status == HttpStatusCode.Forbidden -> BudgetFailure.NotAllowed
            code == "BUDGETING.DUPLICATE_BUDGET" -> BudgetFailure.Duplicate
            code == "BUDGETING.BUDGET_PERIOD_NOT_EMPTY" -> BudgetFailure.PeriodNotEmpty
            code == "BUDGETING.NO_BUDGETS_TO_COPY" -> BudgetFailure.NothingToCopy
            code == "BUDGETING.BUDGET_NOT_FOUND" -> BudgetFailure.NotFound
            code == "BUDGETING.CATEGORY_NOT_EXPENSE" -> BudgetFailure.CategoryNotExpense
            code in CATEGORY_NOT_FOUND_CODES -> BudgetFailure.CategoryNotFound
            code in CATEGORY_NOT_ACTIVE_CODES -> BudgetFailure.CategoryNotActive
            code == "SHARED.CURRENCY_MISMATCH" -> BudgetFailure.CurrencyMismatch
            response.status == HttpStatusCode.Unauthorized -> BudgetFailure.Unauthorized
            response.status == HttpStatusCode.BadRequest -> BudgetFailure.InvalidData
            else -> BudgetFailure.Unknown
        }
    }

    /** Nulo si alguno no es válido o no es del mes pedido: la lista se descarta entera. */
    private fun toDomain(dtos: List<BudgetDto>, month: YearMonth): List<Budget>? =
        dtos.map { dto -> dto.toDomain()?.takeIf { it.month == month } ?: return null }

    private fun BudgetDto.toDomain(): Budget? {
        if (limitAmount.amount <= 0 || !Money.isKnown(limitAmount.currency)) return null
        val month = try {
            YearMonth.parse(period)
        } catch (_: DateTimeParseException) {
            return null
        }
        return Budget(id, categoryId, month, Money(limitAmount.amount, limitAmount.currency))
    }

    @Serializable
    private data class MoneyDto(val amount: Long, val currency: String)

    @Serializable
    private data class BudgetDto(
        val id: String,
        val categoryId: String,
        val period: String,
        val limitAmount: MoneyDto,
    )

    @Serializable
    private data class CopyDto(val budgets: List<BudgetDto>, val omittedArchivedCount: Int)

    @Serializable
    private data class ErrorDto(val error: String? = null)

    private companion object {
        // El backend emite `FINANCIAL_TRACKING.*` y el contrato antiguo documentaba `FINANCIAL.*`: se aceptan los dos.
        private fun financial(code: String) = setOf("FINANCIAL_TRACKING.$code", "FINANCIAL.$code")

        val CATEGORY_NOT_FOUND_CODES = financial("CATEGORY_NOT_FOUND")
        val CATEGORY_NOT_ACTIVE_CODES = financial("CATEGORY_NOT_ACTIVE")
        const val CONNECT_TIMEOUT_MS = 10_000L
        const val REQUEST_TIMEOUT_MS = 15_000L
    }
}
