package com.rocioplata.familyfinaiapp.data.proposals

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.rocioplata.familyfinaiapp.domain.proposals.DismissedProposals
import com.rocioplata.familyfinaiapp.domain.proposals.ProposalDismissalsRepository
import com.rocioplata.familyfinaiapp.session.SessionProvider
import com.rocioplata.familyfinaiapp.session.SessionUnavailableException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Descartes de propuestas en DataStore (RF-05 de la 019): una clave `dismissed_<usuario>_<familia>` con entradas
 * `<huella>@<día epoch>`. Solo la huella SHA-256 de la clave, sin conceptos ni montos. Las de más de
 * [RETENTION_DAYS] días se ignoran al leer y se borran al escribir; una entrada ilegible se ignora.
 */
class ProposalDismissalsRepositoryImpl(
    private val store: DataStore<Preferences>,
    private val sessionProvider: SessionProvider,
    private val today: () -> LocalDate,
) : ProposalDismissalsRepository {
    override fun dismissed(familyId: String): Flow<DismissedProposals> = flow {
        val userId = currentUserId() ?: return@flow emit(DismissedProposals.NONE)
        val key = keyOf(userId, familyId)
        emitAll(
            store.data
                .map { preferences -> DismissedProposals(validEntries(preferences[key]).keys) }
                .distinctUntilChanged(),
        )
    }

    override suspend fun dismiss(familyId: String, key: String) {
        val userId = currentUserId() ?: return
        val preferenceKey = keyOf(userId, familyId)
        val fingerprint = DismissedProposals.fingerprintOf(key)
        val day = today().toEpochDay()
        store.edit { preferences ->
            val entries = validEntries(preferences[preferenceKey]) + (fingerprint to day)
            preferences[preferenceKey] = entries.mapTo(HashSet()) { (print, epochDay) -> "$print$SEPARATOR$epochDay" }
        }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }

    override suspend fun retainFamilies(familyIds: Set<String>) {
        store.edit { preferences ->
            preferences.asMap().keys
                .filter { familyOf(it.name)?.let { family -> family !in familyIds } ?: false }
                .forEach { preferences.remove(it) }
        }
    }

    // Huella → día en que se descartó, solo las vigentes y bien formadas.
    private fun validEntries(raw: Set<String>?): Map<String, Long> {
        val oldest = today().toEpochDay() - RETENTION_DAYS
        return raw.orEmpty().mapNotNull { entry ->
            val print = entry.substringBefore(SEPARATOR, missingDelimiterValue = "")
            val day = entry.substringAfter(SEPARATOR, missingDelimiterValue = "").toLongOrNull()
            if (print.matches(FINGERPRINT) && day != null && day >= oldest) print to day else null
        }.toMap()
    }

    private suspend fun currentUserId(): String? = try {
        sessionProvider.current().userId
    } catch (_: SessionUnavailableException) {
        null
    }

    private fun keyOf(userId: String, familyId: String) = stringSetPreferencesKey("$PREFIX${userId}_$familyId")

    // Los ids del backend son UUID (sin «_»), así que la familia es lo que sigue al último «_».
    private fun familyOf(name: String): String? =
        name.takeIf { it.startsWith(PREFIX) }?.substringAfterLast('_')

    companion object {
        /** Unos 6 meses (P-03). */
        const val RETENTION_DAYS = 183L

        private const val PREFIX = "dismissed_"
        private const val SEPARATOR = '@'
        private val FINGERPRINT = Regex("[0-9a-f]{64}")
    }
}
