package com.rocioplata.familyfinaiapp.data.budgets

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.rocioplata.familyfinaiapp.data.header.Cached
import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.money.Money
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.YearMonth

class BudgetsLocalDataSourceTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val december = YearMonth.of(2026, 12)
    private val january = YearMonth.of(2027, 1)
    private val budgets = listOf(Budget("b-1", "c-1", december, Money(200_000, "CLP")))

    private fun TestScope.store(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(folder.root, "budgets.preferences_pb") }

    @Test
    fun guardarYLeer_porFamiliaYMes() = runTest {
        val local = BudgetsLocalDataSource(store())

        local.save("f-1", december, "u-1", 123, budgets)

        assertEquals(Cached("u-1", 123L, budgets), local.read("f-1", december))
        assertNull(local.read("f-1", january))
        assertNull(local.read("f-2", december))
    }

    @Test
    fun mesSinPresupuestos_seGuardaComoVacio() = runTest {
        val local = BudgetsLocalDataSource(store())

        local.save("f-1", december, "u-1", 123, emptyList())

        assertEquals(Cached("u-1", 123L, emptyList<Budget>()), local.read("f-1", december))
    }

    @Test
    fun versionDesconocidaJsonIlegibleOValorInvalido_sinDatos() = runTest {
        val store = store()
        val local = BudgetsLocalDataSource(store)
        val values = listOf(
            """{"schemaVersion":2,"userId":"u-1","savedAtMillis":1,"value":[]}""",
            "{ roto",
            """{"schemaVersion":1,"userId":"u-1","savedAtMillis":1,""" +
                """"value":[{"id":"b-1","categoryId":"c-1","amountMinor":0,"currency":"CLP"}]}""",
        )

        values.forEach { raw ->
            store.edit { it[stringPreferencesKey("budgets_f-1_2026-12")] = raw }

            assertNull(raw, local.read("f-1", december))
        }
    }

    @Test
    fun quitarUnMes_noTocaLosDemas() = runTest {
        val local = BudgetsLocalDataSource(store())
        local.save("f-1", december, "u-1", 1, budgets)
        local.save("f-1", january, "u-1", 1, emptyList())

        local.remove("f-1", december)

        assertNull(local.read("f-1", december))
        assertEquals(Cached("u-1", 1L, emptyList<Budget>()), local.read("f-1", january))
    }

    @Test
    fun retainFamilies_borraTodosLosMesesDeLasPerdidas() = runTest {
        val local = BudgetsLocalDataSource(store())
        local.save("f-1", december, "u-1", 1, budgets)
        local.save("f-2", december, "u-1", 1, budgets)
        local.save("f-2", january, "u-1", 1, emptyList())

        local.retainFamilies(setOf("f-1"))

        assertEquals(Cached("u-1", 1L, budgets), local.read("f-1", december))
        assertNull(local.read("f-2", december))
        assertNull(local.read("f-2", january))
    }

    @Test
    fun clear_borraTodo() = runTest {
        val local = BudgetsLocalDataSource(store())
        local.save("f-1", december, "u-1", 1, budgets)

        local.clear()

        assertNull(local.read("f-1", december))
    }
}
