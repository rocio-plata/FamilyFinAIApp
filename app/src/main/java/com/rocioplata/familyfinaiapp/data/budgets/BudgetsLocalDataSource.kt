package com.rocioplata.familyfinaiapp.data.budgets

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rocioplata.familyfinaiapp.data.header.Cached
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.money.Money
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.YearMonth

/**
 * Caché de solo lectura offline: un JSON por familia y mes con `schemaVersion`, `userId` y `savedAt`. Una versión
 * desconocida, un valor inválido o un JSON ilegible se tratan como "sin datos".
 */
class BudgetsLocalDataSource(
    private val store: DataStore<Preferences>,
    private val json: Json = Json { ignoreUnknownKeys = true },
) {
    suspend fun read(familyId: String, month: YearMonth): Cached<List<Budget>>? {
        val raw = store.data.first()[keyOf(familyId, month)] ?: return null
        return try {
            val envelope = json.decodeFromString(Envelope.serializer(), raw)
            if (envelope.schemaVersion != SCHEMA_VERSION) return null
            val budgets = envelope.value.map { it.toDomainOrNull(month) ?: return null }
            Cached(envelope.userId, envelope.savedAtMillis, budgets)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    suspend fun save(familyId: String, month: YearMonth, userId: String, savedAtMillis: Long, budgets: List<Budget>) {
        val envelope = Envelope(SCHEMA_VERSION, userId, savedAtMillis, budgets.map(BudgetJson::from))
        val raw = json.encodeToString(Envelope.serializer(), envelope)
        store.edit { it[keyOf(familyId, month)] = raw }
    }

    /** Descarta solo la caché de ese mes (por ejemplo, al caducar a los 7 días). */
    suspend fun remove(familyId: String, month: YearMonth) {
        store.edit { it.remove(keyOf(familyId, month)) }
    }

    suspend fun clear() {
        store.edit { it.clear() }
    }

    /** Borra la caché de las familias que no estén en [familyIds]; las demás no se tocan. */
    suspend fun retainFamilies(familyIds: Set<String>) {
        store.edit { prefs ->
            prefs.asMap().keys
                .filter {
                    it.name.startsWith(KEY_PREFIX) &&
                        it.name.removePrefix(KEY_PREFIX).substringBeforeLast('_') !in familyIds
                }
                .forEach { prefs.remove(stringPreferencesKey(it.name)) }
        }
    }

    private fun keyOf(familyId: String, month: YearMonth) = stringPreferencesKey("$KEY_PREFIX${familyId}_$month")

    @Serializable
    private data class Envelope(
        val schemaVersion: Int,
        val userId: String,
        val savedAtMillis: Long,
        val value: List<BudgetJson>,
    )

    /** El mes no se guarda: es el de la clave. */
    @Serializable
    private data class BudgetJson(val id: String, val categoryId: String, val amountMinor: Long, val currency: String) {
        fun toDomainOrNull(month: YearMonth): Budget? {
            if (amountMinor <= 0 || !Money.isKnown(currency)) return null
            return Budget(id, categoryId, month, Money(amountMinor, currency))
        }

        companion object {
            fun from(budget: Budget) =
                BudgetJson(budget.id, budget.categoryId, budget.limit.amountMinor, budget.limit.currency)
        }
    }

    private companion object {
        const val SCHEMA_VERSION = 1
        const val KEY_PREFIX = "budgets_"
    }
}
