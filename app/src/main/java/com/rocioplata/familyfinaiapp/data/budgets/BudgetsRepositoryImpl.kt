package com.rocioplata.familyfinaiapp.data.budgets

import com.rocioplata.familyfinaiapp.data.cache.CachePolicy
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetFailure
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetResult
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsCopy
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsData
import com.rocioplata.familyfinaiapp.domain.budgets.BudgetsRepository
import com.rocioplata.familyfinaiapp.domain.budgets.NewBudget
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.session.Session
import com.rocioplata.familyfinaiapp.session.SessionFailure
import com.rocioplata.familyfinaiapp.session.SessionProvider
import com.rocioplata.familyfinaiapp.session.SessionUnavailableException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.YearMonth

/**
 * Reglas de caché: se muestra solo la caché del usuario actual y de menos de 7 días; otra cosa se elimina. Con más
 * de 24 h se marca como desactualizada hasta un refresco correcto. El estado es por familia y mes y el backend manda:
 * la caché solo sirve para leer. Los cambios requieren conexión: sin ella no se llama al backend; con éxito se aplican
 * a memoria y caché del mes afectado.
 */
class BudgetsRepositoryImpl(
    private val remote: BudgetsRemoteDataSource,
    private val local: BudgetsLocalDataSource,
    private val sessionProvider: SessionProvider,
    private val connectivity: ConnectivityObserver,
    private val clock: () -> Long = System::currentTimeMillis,
) : BudgetsRepository {
    private data class Key(val familyId: String, val month: YearMonth)

    /** `savedAtMillis` es el de la última descarga completa, no el de un cambio posterior. */
    private data class Entry(val budgets: List<Budget>, val savedAtMillis: Long)

    private val state = MutableStateFlow<Map<Key, Entry>>(emptyMap())

    // Protege solo las escrituras de caché y estado (nunca la red). `clear()` lo usa sin esperar a un refresco en
    // curso, que puede estar esperando la renovación de la sesión, que a su vez termina la sesión y llama a `clear()`.
    // No es reentrante: `loadCache` lo exige y lo toma quien lo llama.
    private val storageLock = Mutex()
    private var clearEpoch = 0

    // Cambios aplicados a cada mes: una descarga pedida antes de un cambio no debe pisarlo. Con `storageLock`.
    private val versions = mutableMapOf<Key, Int>()

    // Familias que el backend dice que siguen siendo del usuario (nulo hasta que se sabe). Con `storageLock`.
    private var knownFamilyIds: Set<String>? = null

    private fun isKnown(familyId: String) = knownFamilyIds?.contains(familyId) != false

    private val refreshLocks = mutableMapOf<Key, Mutex>()
    private val lastRefreshResults = mutableMapOf<Key, BudgetResult<Unit>>()

    override fun budgets(familyId: String, month: YearMonth): Flow<BudgetsData> {
        val key = Key(familyId, month)
        return state
            .map { entries ->
                val entry = entries[key] ?: return@map BudgetsData()
                BudgetsData(entry.budgets, CachePolicy.isStale(entry.savedAtMillis, clock()))
            }
            .onStart {
                val current = session() as? BudgetResult.Success ?: return@onStart
                storageLock.withLock { loadCache(key, current.value.userId) }
            }
            .distinctUntilChanged()
    }

    /** Un refresco a la vez por familia y mes: una llamada simultánea espera y comparte su resultado. */
    override suspend fun refresh(familyId: String, month: YearMonth): BudgetResult<Unit> {
        val key = Key(familyId, month)
        val lock = synchronized(refreshLocks) { refreshLocks.getOrPut(key) { Mutex() } }
        if (!lock.tryLock()) {
            lock.withLock { }
            val shared = synchronized(lastRefreshResults) { lastRefreshResults[key] }
            // Sin resultado compartido (el primero se canceló): se hace el refresco propio.
            return shared ?: refresh(familyId, month)
        }
        try {
            synchronized(lastRefreshResults) { lastRefreshResults.remove(key) }
            val result = fetch(key)
            synchronized(lastRefreshResults) { lastRefreshResults[key] = result }
            return result
        } finally {
            lock.unlock()
        }
    }

    override suspend fun createBudget(familyId: String, budget: NewBudget): BudgetResult<Budget> =
        change(Key(familyId, budget.month), { remote.createBudget(familyId, budget) }) { budgets, created ->
            budgets.filterNot { it.id == created.id } + created
        }

    override suspend fun changeLimit(familyId: String, budget: Budget, limit: Money): BudgetResult<Budget> =
        change(Key(familyId, budget.month), { remote.changeLimit(familyId, budget.id, limit) }) { budgets, changed ->
            budgets.map { if (it.id == changed.id) changed else it }
        }

    override suspend fun deleteBudget(familyId: String, budget: Budget): BudgetResult<Unit> =
        change(Key(familyId, budget.month), { remote.deleteBudget(familyId, budget.id) }) { budgets, _ ->
            budgets.filterNot { it.id == budget.id }
        }

    // El destino estaba vacío (el backend lo exige): lo copiado es todo lo que tiene.
    override suspend fun copyPreviousMonth(familyId: String, month: YearMonth): BudgetResult<BudgetsCopy> =
        change(Key(familyId, month), { remote.copyPreviousMonth(familyId, month) }) { _, copy -> copy.budgets }

    // No espera a un refresco en curso: subir `clearEpoch` hace que ese refresco descarte lo que obtenga.
    override suspend fun clear() = storageLock.withLock {
        clearEpoch++
        knownFamilyIds = null
        versions.clear()
        local.clear()
        state.value = emptyMap()
    }

    override suspend fun retainFamilies(familyIds: Set<String>) = storageLock.withLock {
        knownFamilyIds = familyIds
        local.retainFamilies(familyIds)
        state.update { entries -> entries.filterKeys { it.familyId in familyIds } }
    }

    private suspend fun fetch(key: Key): BudgetResult<Unit> {
        val session = when (val current = session()) {
            is BudgetResult.Failure -> return current
            is BudgetResult.Success -> current.value
        }
        val (epoch, version) = storageLock.withLock {
            loadCache(key, session.userId)
            clearEpoch to versions[key]
        }
        val remoteResult = remote.budgets(key.familyId, key.month)
        if (remoteResult is BudgetResult.Failure) return remoteResult
        val budgets = (remoteResult as BudgetResult.Success).value
        val now = clock()
        storageLock.withLock {
            // Si se borró la caché mientras se esperaba la red, no se guarda nada; si el mes cambió, lo aplicado manda.
            if (epoch != clearEpoch || !isKnown(key.familyId) || version != versions[key]) return@withLock
            local.save(key.familyId, key.month, session.userId, now, budgets)
            state.update { it + (key to Entry(budgets, now)) }
        }
        return BudgetResult.Success(Unit)
    }

    private suspend fun session(): BudgetResult<Session> = try {
        BudgetResult.Success(sessionProvider.current())
    } catch (e: SessionUnavailableException) {
        BudgetResult.Failure(
            when (e.failure) {
                SessionFailure.NOT_SIGNED_IN -> BudgetFailure.Unauthorized
                SessionFailure.UNKNOWN -> BudgetFailure.Unknown
            },
        )
    }

    /** Carga la caché del mes a memoria; descarta la de otro usuario o la de 7 días o más. Requiere `storageLock`. */
    private suspend fun loadCache(key: Key, userId: String) {
        val cached = local.read(key.familyId, key.month)
        when {
            cached == null -> state.update { it - key }
            cached.userId != userId -> {
                local.clear()
                state.value = emptyMap()
            }
            CachePolicy.isExpired(cached.savedAtMillis, clock()) -> {
                local.remove(key.familyId, key.month)
                state.update { it - key }
            }
            else -> state.update { it + (key to Entry(cached.value, cached.savedAtMillis)) }
        }
    }

    /**
     * Ejecuta un cambio: sin conexión no llama al backend; con éxito aplica [apply] al mes en memoria y en caché,
     * conservando el `savedAt` de la última descarga completa. Un fallo no cambia nada. Si el mes no está cargado solo
     * se devuelve el resultado.
     */
    private suspend fun <T> change(
        key: Key,
        request: suspend () -> BudgetResult<T>,
        apply: (List<Budget>, T) -> List<Budget>,
    ): BudgetResult<T> {
        if (!connectivity.isOnline.first()) return BudgetResult.Failure(BudgetFailure.Offline)
        val session = when (val current = session()) {
            is BudgetResult.Failure -> return current
            is BudgetResult.Success -> current.value
        }
        val epoch = storageLock.withLock { clearEpoch }
        val result = request()
        if (result !is BudgetResult.Success) return result
        storageLock.withLock {
            // Si se borró la caché mientras se esperaba la red, no se guarda nada.
            if (epoch != clearEpoch || !isKnown(key.familyId)) return@withLock
            val entry = state.value[key] ?: return@withLock
            versions[key] = (versions[key] ?: 0) + 1
            val updated = Entry(apply(entry.budgets, result.value), entry.savedAtMillis)
            local.save(key.familyId, key.month, session.userId, updated.savedAtMillis, updated.budgets)
            state.update { it + (key to updated) }
        }
        return result
    }
}
