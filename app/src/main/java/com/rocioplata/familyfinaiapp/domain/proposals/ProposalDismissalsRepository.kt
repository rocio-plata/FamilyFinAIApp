package com.rocioplata.familyfinaiapp.domain.proposals

import kotlinx.coroutines.flow.Flow
import java.security.MessageDigest

/**
 * Propuestas descartadas (RF-05 de la 019), por persona y familia. Se guardan en el dispositivo solo como huella de
 * su clave, sin conceptos ni montos legibles, y se olvidan pasado un tiempo.
 */
interface ProposalDismissalsRepository {
    /** Descartadas vigentes de la familia para la persona con sesión; vacío sin sesión. */
    fun dismissed(familyId: String): Flow<DismissedProposals>

    suspend fun dismiss(familyId: String, key: String)

    /** Borra todo al terminar la sesión. */
    suspend fun clear()

    /** Olvida lo de las familias que no estén en [familyIds]. */
    suspend fun retainFamilies(familyIds: Set<String>)
}

/** Huellas de las claves descartadas; `key in descartadas` dice si una propuesta se descartó. */
class DismissedProposals(val fingerprints: Set<String>) {
    operator fun contains(key: String): Boolean = fingerprintOf(key) in fingerprints

    override fun equals(other: Any?): Boolean = other is DismissedProposals && other.fingerprints == fingerprints

    override fun hashCode(): Int = fingerprints.hashCode()

    override fun toString(): String = "DismissedProposals(${fingerprints.size})"

    companion object {
        val NONE = DismissedProposals(emptySet())

        fun of(keys: Collection<String>) = DismissedProposals(keys.mapTo(HashSet(), ::fingerprintOf))

        /** SHA-256 de la clave en hexadecimal: identifica la propuesta sin guardar su contenido. */
        fun fingerprintOf(key: String): String =
            MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}
