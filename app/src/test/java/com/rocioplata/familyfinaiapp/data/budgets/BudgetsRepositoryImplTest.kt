package com.rocioplata.familyfinaiapp.data.budgets

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.session.Session
import com.rocioplata.familyfinaiapp.session.SessionFailure
import com.rocioplata.familyfinaiapp.session.SessionProvider
import com.rocioplata.familyfinaiapp.session.SessionUnavailableException
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.time.YearMonth
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

class BudgetsRepositoryImplTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_000_000_000_000L
    private val jsonHeaders = headersOf(HttpHeaders.ContentType, "application/json")
    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)
    private val food = budget("b-1", "c-1", 200_000)
    private val home = budget("b-2", "c-2", 500_000)

    private fun budget(id: String, categoryId: String, amount: Long, month: YearMonth = YearMonth.of(2026, 12)) =
        Budget(id, categoryId, month, Money(amount, "CLP"))

    private fun json(budget: Budget) =
        """{"id":"${budget.id}","categoryId":"${budget.categoryId}","period":"${budget.month}",""" +
            """"limitAmount":{"amount":${budget.limit.amountMinor},"currency":"${budget.limit.currency}"}}"""

    private fun list(vararg budgets: Budget) = budgets.joinToString(prefix = "[", postfix = "]") { json(it) }

    private class Backend(var body: String) {
        val calls = AtomicInteger()
        var offline = false
        var status = HttpStatusCode.OK
        var gate: CompletableDeferred<Unit>? = null
    }

    private class FakeConnectivity(var online: Boolean = true) : ConnectivityObserver {
        override val isOnline: Flow<Boolean> get() = flowOf(online)
    }

    private class FixedSession(var userId: String = "u-1", var failure: SessionFailure? = null) : SessionProvider {
        override suspend fun current(): Session {
            failure?.let { throw SessionUnavailableException(it) }
            return Session(userId, "tok")
        }
    }

    private class Env(
        val repository: BudgetsRepositoryImpl,
        val local: BudgetsLocalDataSource,
        val backend: Backend,
        val session: FixedSession,
        val connectivity: FakeConnectivity,
        var clock: Long,
    )

    private fun TestScope.env(): Env {
        val backend = Backend(list(food, home))
        val engine = MockEngine {
            backend.calls.incrementAndGet()
            // La respuesta se fija al llegar la petición: así una descarga retenida trae datos antiguos.
            val status = backend.status
            val body = backend.body
            backend.gate?.await()
            if (backend.offline) throw IOException("sin red")
            respond(body, status, jsonHeaders)
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(HttpTimeout)
        }
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "b.preferences_pb") }
        val local = BudgetsLocalDataSource(store)
        val session = FixedSession()
        val connectivity = FakeConnectivity()
        lateinit var env: Env
        val repository = BudgetsRepositoryImpl(
            BudgetsRemoteDataSource(client, "http://x"), local, session, connectivity,
        ) { env.clock }
        env = Env(repository, local, backend, session, connectivity, now)
        return env
    }

    private suspend fun Env.shown(month: YearMonth = YearMonth.of(2026, 12), familyId: String = "f-1") =
        repository.budgets(familyId, month).first()

    private suspend fun Env.cached(month: YearMonth = YearMonth.of(2026, 12), familyId: String = "f-1") =
        local.read(familyId, month)?.value

    /** Mes de diciembre ya descargado y la respuesta preparada para el siguiente cambio. */
    private suspend fun Env.loaded(status: HttpStatusCode, body: String) {
        repository.refresh("f-1", YearMonth.of(2026, 12))
        backend.status = status
        backend.body = body
    }

    @Test
    fun sinCacheNiRefresco_noHayDatos() = runTest {
        val env = env()

        assertEquals(BudgetsData(), env.shown())
    }

    @Test
    fun cacheVigente_seMuestraSinLlamarAlBackend() = runTest {
        val env = env()
        env.local.save("f-1", december, "u-1", now - 1.hours.inWholeMilliseconds, listOf(food))

        assertEquals(BudgetsData(listOf(food), isStale = false), env.shown())
        assertEquals(0, env.backend.calls.get())
    }

    @Test
    fun cacheDeMasDeUnDia_seMarcaDesactualizada() = runTest {
        val env = env()
        env.local.save("f-1", december, "u-1", now - 25.hours.inWholeMilliseconds, listOf(food))

        assertEquals(BudgetsData(listOf(food), isStale = true), env.shown())
    }

    @Test
    fun cacheDeSieteDias_seElimina() = runTest {
        val env = env()
        env.local.save("f-1", december, "u-1", now - 7.days.inWholeMilliseconds, listOf(food))

        assertEquals(BudgetsData(), env.shown())
        assertNull(env.cached())
    }

    @Test
    fun cacheDeOtroUsuario_seElimina() = runTest {
        val env = env()
        env.local.save("f-1", december, "u-2", now, listOf(food))

        assertEquals(BudgetsData(), env.shown())
        assertNull(env.cached())
    }

    @Test
    fun refresco_guardaYPublicaSoloElMesPedido() = runTest {
        val env = env()

        assertEquals(BudgetResult.Success(Unit), env.repository.refresh("f-1", december))

        assertEquals(BudgetsData(listOf(food, home)), env.shown())
        assertEquals(listOf(food, home), env.cached())
        assertEquals(BudgetsData(), env.shown(january))
    }

    @Test
    fun refrescoFallido_conservaLaCache() = runTest {
        val env = env()
        env.local.save("f-1", december, "u-1", now - 25.hours.inWholeMilliseconds, listOf(food))
        env.backend.offline = true

        assertEquals(BudgetResult.Failure(BudgetFailure.Network), env.repository.refresh("f-1", december))

        assertEquals(BudgetsData(listOf(food), isStale = true), env.shown())
    }

    @Test
    fun sinSesion_noLlamaAlBackend() = runTest {
        val env = env()
        env.session.failure = SessionFailure.NOT_SIGNED_IN

        assertEquals(BudgetResult.Failure(BudgetFailure.Unauthorized), env.repository.refresh("f-1", december))
        assertEquals(0, env.backend.calls.get())
    }

    @Test
    fun refrescosSimultaneos_hacenUnaSolaPeticion() = runTest {
        val env = env()
        env.backend.gate = CompletableDeferred()

        val first = async { env.repository.refresh("f-1", december) }
        val second = async { env.repository.refresh("f-1", december) }
        waitForCalls(env, 1)
        env.backend.gate!!.complete(Unit)

        assertEquals(BudgetResult.Success(Unit), first.await())
        assertEquals(BudgetResult.Success(Unit), second.await())
        assertEquals(1, env.backend.calls.get())
    }

    @Test
    fun sinConexion_ningunCambioLlamaAlBackend() = runTest {
        val env = env()
        env.connectivity.online = false
        val offline = BudgetResult.Failure(BudgetFailure.Offline)

        assertEquals(offline, env.repository.createBudget("f-1", NewBudget("c-3", december, food.limit)))
        assertEquals(offline, env.repository.changeLimit("f-1", food, Money(1, "CLP")))
        assertEquals(offline, env.repository.deleteBudget("f-1", food))
        assertEquals(offline, env.repository.copyPreviousMonth("f-1", december))
        assertEquals(0, env.backend.calls.get())
    }

    @Test
    fun alta_seAnadeAMemoriaYCacheConservandoLaFecha() = runTest {
        val env = env()
        val leisure = budget("b-3", "c-3", 50_000)
        env.loaded(HttpStatusCode.Created, json(leisure))
        env.clock = now + 25.hours.inWholeMilliseconds

        env.repository.createBudget("f-1", NewBudget("c-3", december, leisure.limit))

        assertEquals(BudgetsData(listOf(food, home, leisure), isStale = true), env.shown())
        assertEquals(now, env.local.read("f-1", december)?.savedAtMillis)
    }

    @Test
    fun cambioDeMonto_sustituyeSoloEse() = runTest {
        val env = env()
        val changed = food.copy(limit = Money(250_000, "CLP"))
        env.loaded(HttpStatusCode.OK, json(changed))

        env.repository.changeLimit("f-1", food, changed.limit)

        assertEquals(listOf(changed, home), env.shown().budgets)
        assertEquals(listOf(changed, home), env.cached())
    }

    @Test
    fun borrado_quitaSoloEse() = runTest {
        val env = env()
        env.loaded(HttpStatusCode.NoContent, "")

        env.repository.deleteBudget("f-1", food)

        assertEquals(listOf(home), env.shown().budgets)
        assertEquals(listOf(home), env.cached())
    }

    @Test
    fun copia_llenaElMesDestinoSinTocarElDeOrigen() = runTest {
        val env = env()
        env.repository.refresh("f-1", december)
        env.backend.body = "[]"
        env.repository.refresh("f-1", january)
        val copied = budget("b-9", "c-1", 200_000, january)
        env.backend.status = HttpStatusCode.Created
        env.backend.body = """{"period":"2027-01","budgets":${list(copied)},"omittedArchivedCount":1}"""

        env.repository.copyPreviousMonth("f-1", january)

        assertEquals(listOf(copied), env.shown(january).budgets)
        assertEquals(listOf(copied), env.cached(january))
        assertEquals(listOf(food, home), env.shown().budgets)
    }

    @Test
    fun cambioRechazado_noModificaNada() = runTest {
        val env = env()
        env.loaded(HttpStatusCode.NotFound, """{"error":"BUDGETING.BUDGET_NOT_FOUND"}""")

        assertEquals(BudgetResult.Failure(BudgetFailure.NotFound), env.repository.deleteBudget("f-1", food))

        assertEquals(listOf(food, home), env.shown().budgets)
        assertEquals(listOf(food, home), env.cached())
    }

    @Test
    fun cambioEnUnMesSinCargar_noInventaUnaLista() = runTest {
        val env = env()
        env.backend.status = HttpStatusCode.Created
        env.backend.body = json(food)

        env.repository.createBudget("f-1", NewBudget("c-1", december, food.limit))

        assertNull(env.cached())
        assertEquals(BudgetsData(), env.shown())
    }

    @Test
    fun descargaAnteriorAUnCambio_noLoPisa() = runTest {
        val env = env()
        env.repository.refresh("f-1", december)
        val gate = CompletableDeferred<Unit>()
        env.backend.gate = gate
        val refresh = async { env.repository.refresh("f-1", december) }
        waitForCalls(env, 2)
        env.backend.gate = null
        env.backend.status = HttpStatusCode.NoContent
        env.backend.body = ""

        env.repository.deleteBudget("f-1", food)
        gate.complete(Unit)
        refresh.await()

        assertEquals(listOf(home), env.shown().budgets)
        assertEquals(listOf(home), env.cached())
    }

    @Test
    fun clearDuranteUnRefresco_noGuardaNada() = runTest {
        val env = env()
        env.backend.gate = CompletableDeferred()
        val refresh = async { env.repository.refresh("f-1", december) }
        waitForCalls(env, 1)

        env.repository.clear()
        env.backend.gate!!.complete(Unit)
        refresh.await()

        assertNull(env.cached())
    }

    @Test
    fun familiaPerdida_seBorraYUnaDescargaEnCursoNoSeGuarda() = runTest {
        val env = env()
        env.repository.refresh("f-1", december)
        env.repository.refresh("f-2", december)
        env.backend.gate = CompletableDeferred()
        val refresh = async { env.repository.refresh("f-2", january) }
        waitForCalls(env, 3)

        env.repository.retainFamilies(setOf("f-1"))
        env.backend.gate!!.complete(Unit)
        refresh.await()

        assertEquals(listOf(food, home), env.cached())
        assertNull(env.cached(familyId = "f-2"))
        assertNull(env.cached(january, "f-2"))
    }

    // La caché usa hilos reales: se espera a que la petición llegue antes de seguir.
    private fun TestScope.waitForCalls(env: Env, expected: Int) {
        val deadline = System.currentTimeMillis() + 5_000
        while (env.backend.calls.get() < expected) {
            check(System.currentTimeMillis() < deadline) { "La petición no llegó" }
            runCurrent()
            Thread.sleep(1)
        }
    }
}
