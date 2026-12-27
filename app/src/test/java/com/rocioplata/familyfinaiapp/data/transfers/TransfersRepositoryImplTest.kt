package com.rocioplata.familyfinaiapp.data.transfers

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.rocioplata.familyfinaiapp.data.movements.MovementsLocalDataSource
import com.rocioplata.familyfinaiapp.data.movements.MovementsRemoteDataSource
import com.rocioplata.familyfinaiapp.data.movements.MovementsRepositoryImpl
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferChanges
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.session.Session
import com.rocioplata.familyfinaiapp.session.SessionProvider
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/** Con el repositorio de movimientos real, para comprobar lo que ve cada familia (CA-06, CA-12, CA-14). */
class TransfersRepositoryImplTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val now = 1_800_000_000_000L
    private val november = YearMonth.of(2026, 11)

    private inner class Env(scope: TestScope) {
        var online = true
        var calls = 0
        var status = HttpStatusCode.Created
        var body = transferJson()
        var userId = "u-1"
        val received = CompletableDeferred<Unit>()
        var gate: CompletableDeferred<Unit>? = null

        private val client = mockClient { request ->
            calls++
            received.complete(Unit)
            gate?.await()
            if (request.method == HttpMethod.Delete && status.value < 300) {
                respond("", HttpStatusCode.NoContent)
            } else {
                respond(body, status, jsonHeaders)
            }
        }
        private val connectivity = object : ConnectivityObserver {
            override val isOnline: Flow<Boolean> get() = flowOf(online)
        }
        private val session = object : SessionProvider {
            override suspend fun current() = Session(userId, "tok")
        }
        val local = MovementsLocalDataSource(
            PreferenceDataStoreFactory.create(scope = scope.backgroundScope) {
                File(folder.root, "movements.preferences_pb")
            },
        )
        val movements = MovementsRepositoryImpl(
            MovementsRemoteDataSource(client, "http://x", fixedDates), local, session, connectivity, fixedDates,
        ) { now }
        val repository =
            TransfersRepositoryImpl(TransfersRemoteDataSource(client, "http://x", fixedDates), movements, connectivity)

        suspend fun ids(familyId: String) = movements.movements(familyId, november).first().movements?.map { it.id }
    }

    /** Noviembre cargado y vacío en las dos familias. */
    private suspend fun TestScope.loaded() = Env(this).also { env ->
        for (family in listOf("f-1", "f-2")) {
            env.local.save(family, november, "u-1", now, emptyList())
            env.movements.movements(family, november).first()
        }
    }

    private fun offline() = TransferResult.Failure(TransferFailure.Movement(MovementFailure.Offline))

    @Test
    fun crear_dejaCadaParteEnSuFamiliaSinCambiarElUltimoMedio() = runTest {
        val env = loaded()

        val result = env.repository.createTransfer("f-1", newTransfer)

        assertEquals("tr-1", (result as TransferResult.Success).value.id)
        assertEquals(listOf("i-1"), env.ids("f-1"))
        assertEquals(listOf("i-2"), env.ids("f-2"))
        assertNull(env.movements.lastUsedPaymentMethodId("f-1"))
        assertNull(env.movements.lastUsedPaymentMethodId("f-2"))
    }

    @Test
    fun repetirElAlta_noDuplicaEnLosListados() = runTest {
        val env = loaded()

        repeat(2) { env.repository.createTransfer("f-1", newTransfer) }

        assertEquals(listOf("i-1"), env.ids("f-1"))
        assertEquals(listOf("i-2"), env.ids("f-2"))
    }

    @Test
    fun editar_aplicaLoQueDevuelveElBackendALasDosFamilias() = runTest {
        val env = loaded()
        env.repository.createTransfer("f-1", newTransfer)
        env.status = HttpStatusCode.OK
        env.body = transferJson(amount = 70_000, occurredOn = "2026-11-12T15:00:00.000Z")

        val changes = TransferChanges(amount = Money(70_000, "CLP"), date = LocalDate.of(2026, 11, 12))
        assertEquals(TransferResult.Success(Unit), env.repository.editTransfer("f-1", "tr-1", changes))

        for (family in listOf("f-1", "f-2")) {
            val movement = env.movements.movements(family, november).first().movements.orEmpty().single()
            assertEquals(Money(70_000, "CLP"), movement.amount)
            assertEquals(LocalDate.of(2026, 11, 12), movement.date)
        }
    }

    @Test
    fun eliminar_quitaLasDosPartes() = runTest {
        val env = loaded()
        env.repository.createTransfer("f-1", newTransfer)

        assertEquals(TransferResult.Success(Unit), env.repository.deleteTransfer("f-2", "tr-1"))

        assertEquals(emptyList<String>(), env.ids("f-1"))
        assertEquals(emptyList<String>(), env.ids("f-2"))
    }

    @Test
    fun unFallo_noCambiaNingunaFamilia() = runTest {
        val env = loaded()
        env.repository.createTransfer("f-1", newTransfer)
        env.status = HttpStatusCode.Forbidden
        env.body = """{"error":"FINANCIAL_TRACKING.TRANSFER_NOT_MANAGEABLE"}"""

        val failure = TransferResult.Failure(TransferFailure.NotManageable)
        assertEquals(failure, env.repository.editTransfer("f-1", "tr-1", TransferChanges(title = "x")))
        assertEquals(failure, env.repository.deleteTransfer("f-1", "tr-1"))

        assertEquals(listOf("i-1"), env.ids("f-1"))
        assertEquals(listOf("i-2"), env.ids("f-2"))
    }

    @Test
    fun sinConexion_noLlamaAlBackend() = runTest {
        val env = loaded()
        env.online = false

        assertEquals(offline(), env.repository.createTransfer("f-1", newTransfer))
        assertEquals(offline(), env.repository.transfer("f-1", "tr-1"))
        assertEquals(offline(), env.repository.editTransfer("f-1", "tr-1", TransferChanges(title = "x")))
        assertEquals(offline(), env.repository.deleteTransfer("f-1", "tr-1"))
        assertEquals(0, env.calls)
    }

    @Test
    fun editarSinCambios_noLlamaAlBackend() = runTest {
        val env = loaded()

        assertEquals(TransferResult.Success(Unit), env.repository.editTransfer("f-1", "tr-1", TransferChanges()))
        assertEquals(0, env.calls)
    }

    @Test
    fun siLaSesionCambiaDuranteElAlta_laRespuestaNoLlegaALaOtraPersona() = runTest {
        val env = loaded()
        val gate = CompletableDeferred<Unit>()
        env.gate = gate
        val create = async { env.repository.createTransfer("f-1", newTransfer) }
        env.received.await()

        env.movements.clear()
        env.userId = "u-2"
        env.local.save("f-1", november, "u-2", now, emptyList())
        env.movements.movements("f-1", november).first()
        gate.complete(Unit)
        create.await()

        assertEquals(emptyList<String>(), env.ids("f-1"))
    }
}
