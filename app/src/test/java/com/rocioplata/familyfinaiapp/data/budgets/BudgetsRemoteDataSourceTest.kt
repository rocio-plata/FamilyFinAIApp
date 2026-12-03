package com.rocioplata.familyfinaiapp.data.budgets

import com.rocioplata.familyfinaiapp.data.network.SessionAuth
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.money.Money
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.time.YearMonth

class BudgetsRemoteDataSourceTest {
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val december = YearMonth.of(2026, 12)
    private val food = Budget("b-1", "c-1", december, Money(200_000, "CLP"))
    private val newBudget = NewBudget("c-1", december, Money(200_000, "CLP"))
    private val requests = mutableListOf<HttpRequestData>()

    private fun source(
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): BudgetsRemoteDataSource {
        val client = HttpClient(MockEngine { requests += it; handler(it) }) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
            install(SessionAuth) { accessToken = { "tok" } }
        }
        return BudgetsRemoteDataSource(client, "http://localhost:3000/")
    }

    private fun replying(status: HttpStatusCode, body: String = "") = source { respond(body, status, jsonHeaders) }

    private fun budgetJson(
        id: String = "b-1",
        period: String = "2026-12",
        amount: Long = 200_000,
        currency: String = "CLP",
    ) = """{"id":"$id","categoryId":"c-1","period":"$period",""" +
        """"limitAmount":{"amount":$amount,"currency":"$currency"}}"""

    private fun <T> BudgetResult<T>.failure(): BudgetFailure = (this as BudgetResult.Failure).failure

    private fun <T> BudgetResult<T>.value(): T = (this as BudgetResult.Success).value

    private fun HttpRequestData.text(): String = (body as TextContent).text

    @Test
    fun listado_pideElMesYEnviaBearer() = runTest {
        val source = replying(HttpStatusCode.OK, "[${budgetJson()}]")

        val result = source.budgets("f-1", december)

        assertEquals(listOf(food), result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Get, request.method)
        assertEquals("/families/f-1/budgets", request.url.encodedPath)
        assertEquals("2026-12", request.url.parameters["period"])
        assertEquals("Bearer tok", request.headers[HttpHeaders.Authorization])
    }

    @Test
    fun alta_enviaCategoriaMesMontoYMoneda() = runTest {
        val source = replying(HttpStatusCode.Created, budgetJson())

        val result = source.createBudget("f-1", newBudget)

        assertEquals(food, result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/families/f-1/budgets", request.url.encodedPath)
        assertEquals("""{"categoryId":"c-1","period":"2026-12","amount":200000,"currency":"CLP"}""", request.text())
    }

    @Test
    fun cambioDeMonto_enviaMontoYMoneda() = runTest {
        val source = replying(HttpStatusCode.OK, budgetJson(amount = 300_000))

        val result = source.changeLimit("f-1", "b-1", Money(300_000, "CLP"))

        assertEquals(Money(300_000, "CLP"), result.value().limit)
        val request = requests.single()
        assertEquals(HttpMethod.Patch, request.method)
        assertEquals("/families/f-1/budgets/b-1", request.url.encodedPath)
        assertEquals("""{"amount":300000,"currency":"CLP"}""", request.text())
    }

    @Test
    fun borrado_noEnviaCuerpoNiContentType() = runTest {
        val source = source { respond("", HttpStatusCode.NoContent) }

        val result = source.deleteBudget("f-1", "b-1")

        assertEquals(Unit, result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Delete, request.method)
        assertEquals("/families/f-1/budgets/b-1", request.url.encodedPath)
        assertNull(request.body.contentType)
        assertNull(request.headers[HttpHeaders.ContentType])
    }

    @Test
    fun copia_devuelveLoCreadoYLasOmitidas() = runTest {
        val source = replying(
            HttpStatusCode.Created,
            """{"period":"2026-12","budgets":[${budgetJson()}],"omittedArchivedCount":2}""",
        )

        val result = source.copyPreviousMonth("f-1", december)

        assertEquals(BudgetsCopy(listOf(food), 2), result.value())
        val request = requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/families/f-1/budgets/copy-previous", request.url.encodedPath)
        assertEquals("""{"period":"2026-12"}""", request.text())
    }

    @Test
    fun codigosDeError_seTraducen() = runTest {
        val cases = listOf(
            Triple(HttpStatusCode.Conflict, "BUDGETING.DUPLICATE_BUDGET", BudgetFailure.Duplicate),
            Triple(HttpStatusCode.Conflict, "BUDGETING.BUDGET_PERIOD_NOT_EMPTY", BudgetFailure.PeriodNotEmpty),
            Triple(HttpStatusCode.BadRequest, "BUDGETING.NO_BUDGETS_TO_COPY", BudgetFailure.NothingToCopy),
            Triple(HttpStatusCode.NotFound, "BUDGETING.BUDGET_NOT_FOUND", BudgetFailure.NotFound),
            Triple(HttpStatusCode.BadRequest, "BUDGETING.CATEGORY_NOT_EXPENSE", BudgetFailure.CategoryNotExpense),
            Triple(HttpStatusCode.NotFound, "FINANCIAL_TRACKING.CATEGORY_NOT_FOUND", BudgetFailure.CategoryNotFound),
            Triple(HttpStatusCode.NotFound, "FINANCIAL.CATEGORY_NOT_FOUND", BudgetFailure.CategoryNotFound),
            Triple(HttpStatusCode.BadRequest, "FINANCIAL_TRACKING.CATEGORY_NOT_ACTIVE", BudgetFailure.CategoryNotActive),
            Triple(HttpStatusCode.BadRequest, "FINANCIAL.CATEGORY_NOT_ACTIVE", BudgetFailure.CategoryNotActive),
            Triple(HttpStatusCode.Conflict, "SHARED.CURRENCY_MISMATCH", BudgetFailure.CurrencyMismatch),
            Triple(HttpStatusCode.BadRequest, "BUDGETING.INVALID_BUDGET_AMOUNT", BudgetFailure.InvalidData),
            Triple(HttpStatusCode.BadRequest, "HTTP.INVALID_REQUEST_BODY", BudgetFailure.InvalidData),
            Triple(HttpStatusCode.Forbidden, "CUALQUIERA", BudgetFailure.NotAllowed),
            Triple(HttpStatusCode.Unauthorized, "IDENTITY.UNAUTHENTICATED", BudgetFailure.Unauthorized),
            Triple(HttpStatusCode.InternalServerError, "OTRO", BudgetFailure.Unknown),
        )

        cases.forEach { (status, code, expected) ->
            val source = replying(status, """{"error":"$code","message":"texto que no se lee"}""")

            assertEquals(code, expected, source.createBudget("f-1", newBudget).failure())
        }
    }

    @Test
    fun errorEnCadaRuta_seDevuelveComoFallo() = runTest {
        val source = replying(HttpStatusCode.Forbidden)

        assertEquals(BudgetFailure.NotAllowed, source.budgets("f-1", december).failure())
        assertEquals(BudgetFailure.NotAllowed, source.createBudget("f-1", newBudget).failure())
        assertEquals(BudgetFailure.NotAllowed, source.changeLimit("f-1", "b-1", food.limit).failure())
        assertEquals(BudgetFailure.NotAllowed, source.deleteBudget("f-1", "b-1").failure())
        assertEquals(BudgetFailure.NotAllowed, source.copyPreviousMonth("f-1", december).failure())
    }

    @Test
    fun sinRedOTiempoAgotado_esFalloDeRed() = runTest {
        val offline = source { throw IOException("sin red") }
        val timeout = source { throw HttpRequestTimeoutException("http://x", 1) }

        assertEquals(BudgetFailure.Network, offline.budgets("f-1", december).failure())
        assertEquals(BudgetFailure.Network, timeout.deleteBudget("f-1", "b-1").failure())
    }

    @Test
    fun datosMalFormados_noSeAceptan() = runTest {
        val bodies = listOf(
            "no es json",
            """[{"id":"b-1"}]""",
            "[${budgetJson(amount = 0)}]",
            "[${budgetJson(currency = "XYZ1")}]",
            "[${budgetJson(period = "diciembre")}]",
            // De otro mes que el pedido.
            "[${budgetJson(period = "2026-11")}]",
            // Uno inválido descarta la lista entera: un total parcial engañaría.
            "[${budgetJson()},${budgetJson(id = "b-2", amount = -1)}]",
        )

        bodies.forEach { body ->
            val source = replying(HttpStatusCode.OK, body)

            assertEquals(body, BudgetFailure.InvalidData, source.budgets("f-1", december).failure())
        }
        assertEquals(
            BudgetFailure.InvalidData,
            replying(HttpStatusCode.Created, """{"period":"2026-12","budgets":[],"omittedArchivedCount":-1}""")
                .copyPreviousMonth("f-1", december).failure(),
        )
    }

    @Test
    fun cancelacion_seRelanza() {
        val source = source { throw CancellationException("cancelado") }

        assertThrows(CancellationException::class.java) { runBlocking { source.budgets("f-1", december) } }
    }
}
