package com.rocioplata.familyfinaiapp.data.proposals

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.rocioplata.familyfinaiapp.domain.proposals.DismissedProposals
import com.rocioplata.familyfinaiapp.session.Session
import com.rocioplata.familyfinaiapp.session.SessionFailure
import com.rocioplata.familyfinaiapp.session.SessionProvider
import com.rocioplata.familyfinaiapp.session.SessionUnavailableException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDate

class ProposalDismissalsRepositoryImplTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file get() = File(folder.root, "proposal_dismissals.preferences_pb")
    private var today = LocalDate.of(2026, 12, 13)
    private var userId: String? = "u-1"

    private val session = object : SessionProvider {
        override suspend fun current(): Session =
            Session(userId ?: throw SessionUnavailableException(SessionFailure.NOT_SIGNED_IN), "token")
    }

    private fun TestScope.newRepository() = ProposalDismissalsRepositoryImpl(
        store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file },
        sessionProvider = session,
        today = { today },
    )

    private val key = "recurring|netflix|subs|2026-12"

    @Test
    fun descartar_seRecuerdaAlVolverACrearElRepositorio() = runTest {
        newRepository().dismiss("f-1", key)

        // Otra instancia con otro DataStore sobre el mismo archivo, como tras reiniciar la app.
        val reopened = ProposalDismissalsRepositoryImpl(
            PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "copy.preferences_pb").also { file.copyTo(it) } },
            session,
        ) { today }

        val dismissed = reopened.dismissed("f-1").first()
        assertTrue(key in dismissed)
        assertFalse("recurring|netflix|subs|2027-01" in dismissed)
    }

    @Test
    fun separadoPorUsuarioYFamilia() = runTest {
        val repository = newRepository()
        repository.dismiss("f-1", key)

        assertFalse(key in repository.dismissed("f-2").first())
        userId = "u-2"
        assertFalse(key in repository.dismissed("f-1").first())
        userId = "u-1"
        assertTrue(key in repository.dismissed("f-1").first())
    }

    @Test
    fun sinSesion_nadaDescartadoYNoGuarda() = runTest {
        userId = null
        val repository = newRepository()

        repository.dismiss("f-1", key)

        assertEquals(DismissedProposals.NONE, repository.dismissed("f-1").first())
        userId = "u-1"
        assertFalse(key in repository.dismissed("f-1").first())
    }

    @Test
    fun caducaA183Dias() = runTest {
        val repository = newRepository()
        repository.dismiss("f-1", key)

        today = today.plusDays(183)
        assertTrue(key in repository.dismissed("f-1").first())
        today = today.plusDays(1)
        assertFalse(key in repository.dismissed("f-1").first())
    }

    @Test
    fun alEscribir_seBorranLasCaducadas() = runTest {
        val repository = newRepository()
        repository.dismiss("f-1", key)
        today = today.plusDays(200)

        repository.dismiss("f-1", "budgets|2027-07")

        today = LocalDate.of(2026, 12, 13)
        val dismissed = repository.dismissed("f-1").first()
        assertFalse(key in dismissed)
        assertTrue("budgets|2027-07" in dismissed)
    }

    @Test
    fun elArchivoNoContieneLaClaveEnClaro() = runTest {
        newRepository().dismiss("f-1", key)

        val bytes = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse(bytes.contains("netflix"))
        assertTrue(bytes.contains(DismissedProposals.fingerprintOf(key)))
    }

    @Test
    fun clear_borraTodo() = runTest {
        val repository = newRepository()
        repository.dismiss("f-1", key)

        repository.clear()

        assertFalse(key in repository.dismissed("f-1").first())
    }

    @Test
    fun retainFamilies_olvidaSoloLasPerdidas() = runTest {
        val repository = newRepository()
        repository.dismiss("f-1", key)
        repository.dismiss("f-2", key)

        repository.retainFamilies(setOf("f-2"))

        assertFalse(key in repository.dismissed("f-1").first())
        assertTrue(key in repository.dismissed("f-2").first())
    }

    @Test
    fun entradaIlegible_seIgnora() = runTest {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) { file }
        store.edit {
            it[stringSetPreferencesKey("dismissed_u-1_f-1")] = setOf(
                "no-es-huella@1", "${DismissedProposals.fingerprintOf(key)}@x", "sin-separador",
                "${DismissedProposals.fingerprintOf("budgets|2026-12")}@${today.toEpochDay()}",
            )
        }
        val repository = ProposalDismissalsRepositoryImpl(store, session) { today }

        val dismissed = repository.dismissed("f-1").first()
        assertEquals(1, dismissed.fingerprints.size)
        assertTrue("budgets|2026-12" in dismissed)
    }
}
