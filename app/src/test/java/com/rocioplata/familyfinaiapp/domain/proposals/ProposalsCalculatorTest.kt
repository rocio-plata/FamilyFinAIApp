package com.rocioplata.familyfinaiapp.domain.proposals

import com.rocioplata.familyfinaiapp.domain.budgets.Budget
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.movements.TransferLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class ProposalsCalculatorTest {
    private var nextId = 0
    private val today = LocalDate.of(2026, 12, 12)

    private fun category(
        id: String,
        type: CategoryType = CategoryType.EXPENSE,
        status: CategoryStatus = CategoryStatus.ACTIVE,
        tags: List<Tag> = emptyList(),
    ) = Category(id, type, "Cat $id", null, status, tags)

    private val categories = listOf(
        category("food"),
        category("transport", tags = listOf(Tag("t-app", "App", TagStatus.ACTIVE, 0), Tag("t-old", "Taxi", TagStatus.DEPRECATED, 1))),
        category("subs"),
        category("other"),
        category("old", status = CategoryStatus.DEPRECATED),
        category("salary", type = CategoryType.INCOME),
    )

    private fun movement(
        monthsAgo: Long,
        day: Int,
        amount: Long,
        title: String = "Movimiento",
        categoryId: String = "food",
        type: MovementType = MovementType.EXPENSE,
        currency: String = "CLP",
        tagId: String? = null,
        paymentMethodId: String? = "p-1",
        createdAt: Instant = Instant.EPOCH,
    ) = Movement(
        id = "m-${nextId++}", type = type, amount = Money(amount, currency), categoryId = categoryId, tagId = tagId,
        paymentMethodId = paymentMethodId, title = title, note = null,
        date = YearMonth.from(today).minusMonths(monthsAgo).atDay(day), recordedBy = "u-1", createdAt = createdAt,
    )

    private fun proposals(
        movements: List<Movement>,
        at: LocalDate = today,
        currentBudgets: List<Budget>? = listOf(budget("food", at)),
        nextBudgets: List<Budget>? = listOf(budget("food", at, 1)),
        dismissed: Set<String> = emptySet(),
        familyCurrency: String? = "CLP",
    ): List<Proposal> {
        val month = YearMonth.from(at)
        fun of(monthsAgo: Long) = movements.filter { YearMonth.from(it.date) == month.minusMonths(monthsAgo) }
        return ProposalsCalculator.proposals(
            ProposalsInput(
                today = at,
                current = of(0),
                previous = listOf(of(1), of(2), of(3)),
                currentBudgets = currentBudgets,
                nextBudgets = nextBudgets,
                categories = categories,
                familyCurrency = familyCurrency,
                dismissed = DismissedProposals.of(dismissed),
            ),
        )
    }

    private fun budget(categoryId: String, at: LocalDate, monthsAhead: Long = 0) =
        Budget("b-$categoryId-$monthsAhead", categoryId, YearMonth.from(at).plusMonths(monthsAhead), Money(1_000, "CLP"))

    private fun netflix(monthsAgo: Long, day: Int = 5, amount: Long = 9_990, title: String = "Netflix", categoryId: String = "subs") =
        movement(monthsAgo, day, amount, title, categoryId, paymentMethodId = "p-card", tagId = null)

    private inline fun <reified T : Proposal> List<Proposal>.only(): List<T> = filterIsInstance<T>()

    // --- Recurrente que falta (RF-07, CA-02, CA-03) ---

    @Test
    fun recurrente_tresMesesSinRegistrarEsteMes_seProponeConLosDatosDelUltimo() {
        val movements = listOf(
            netflix(3, amount = 9_490),
            netflix(2, amount = 9_990),
            netflix(1, day = 4, amount = 9_990, title = "  NETFLIX "),
        )

        val proposal = proposals(movements, at = today.withDayOfMonth(9)).only<Proposal.MissingRecurring>().single()

        assertEquals("NETFLIX", proposal.title)
        assertEquals("subs", proposal.category.id)
        assertEquals("p-card", proposal.paymentMethodId)
        assertEquals(Money(9_990, "CLP"), proposal.lastAmount)
        assertEquals(5, proposal.usualDay)
        assertEquals("recurring|netflix|subs|2026-12", proposal.key)
    }

    @Test
    fun recurrente_soloTrasTresDiasDeMargen() {
        val movements = listOf(netflix(3), netflix(2), netflix(1))

        assertTrue(proposals(movements, at = today.withDayOfMonth(8)).only<Proposal.MissingRecurring>().isEmpty())
        assertEquals(1, proposals(movements, at = today.withDayOfMonth(9)).only<Proposal.MissingRecurring>().size)
    }

    @Test
    fun recurrente_dosDeTresMeses_noSePropone() {
        val movements = listOf(netflix(3), netflix(1))

        assertTrue(proposals(movements).only<Proposal.MissingRecurring>().isEmpty())
    }

    @Test
    fun recurrente_montoFueraDel10PorCiento_noSePropone() {
        val tooHigh = listOf(netflix(3, amount = 10_000), netflix(2, amount = 10_000), netflix(1, amount = 11_500))
        val limit = listOf(netflix(3, amount = 9_000), netflix(2, amount = 11_000), netflix(1, amount = 10_000))

        assertTrue(proposals(tooHigh).only<Proposal.MissingRecurring>().isEmpty())
        assertEquals(1, proposals(limit).only<Proposal.MissingRecurring>().size)
    }

    @Test
    fun recurrente_yaRegistradoEsteMesEnCualquierCategoria_noSePropone() {
        val movements = listOf(netflix(3), netflix(2), netflix(1), netflix(0, day = 2, categoryId = "other", title = "netflix"))

        assertTrue(proposals(movements).only<Proposal.MissingRecurring>().isEmpty())
    }

    @Test
    fun recurrente_ignoraOtraMoneda() {
        val movements = listOf(netflix(3), netflix(2), movement(1, 5, 999, "Netflix", "subs", currency = "USD"))

        assertTrue(proposals(movements).only<Proposal.MissingRecurring>().isEmpty())
    }

    @Test
    fun recurrente_diaHabitualConTopeEnLaLongitudDelMes() {
        // Febrero de 2027 tiene 28 días: un recurrente del 30 se espera el 28 y faltaría desde el... 31 (nunca).
        val feb = LocalDate.of(2027, 2, 28)
        val movements = listOf(
            Movement("a", MovementType.EXPENSE, Money(100, "CLP"), "subs", null, null, "Arriendo", null, LocalDate.of(2026, 11, 30), "u", Instant.EPOCH),
            Movement("b", MovementType.EXPENSE, Money(100, "CLP"), "subs", null, null, "Arriendo", null, LocalDate.of(2026, 12, 30), "u", Instant.EPOCH),
            Movement("c", MovementType.EXPENSE, Money(100, "CLP"), "subs", null, null, "Arriendo", null, LocalDate.of(2027, 1, 30), "u", Instant.EPOCH),
        )

        val month = YearMonth.from(feb)
        fun of(monthsAgo: Long) = movements.filter { YearMonth.from(it.date) == month.minusMonths(monthsAgo) }
        val result = ProposalsCalculator.proposals(
            ProposalsInput(feb, of(0), listOf(of(1), of(2), of(3)), null, null, categories, "CLP"),
        )

        assertTrue(result.isEmpty())
    }

    @Test
    fun recurrente_ordenPorDiaHabitual() {
        val movements = listOf(
            netflix(3, day = 6, title = "Spotify"), netflix(2, day = 6, title = "Spotify"), netflix(1, day = 6, title = "Spotify"),
            netflix(3, day = 2, title = "Gimnasio"), netflix(2, day = 2, title = "Gimnasio"), netflix(1, day = 2, title = "Gimnasio"),
        )

        assertEquals(listOf("Gimnasio", "Spotify"), proposals(movements).only<Proposal.MissingRecurring>().map { it.title })
    }

    @Test
    fun sinMonedaDeLaFamilia_sinPropuestas() {
        assertTrue(proposals(listOf(netflix(3), netflix(2), netflix(1)), familyCurrency = null).isEmpty())
    }

    // --- Presupuestos del mes (RF-09, CA-05) ---

    @Test
    fun presupuestos_mesEnCursoVacio_promedioRedondeadoADosCifras() {
        val movements = listOf(
            movement(3, 1, 300_000), movement(2, 1, 310_000), movement(1, 1, 345_000),
            movement(1, 3, 50_000, categoryId = "transport"),
        )

        val plan = proposals(movements, currentBudgets = emptyList()).only<Proposal.BudgetPlan>().single()

        assertEquals(YearMonth.of(2026, 12), plan.month)
        assertEquals("budgets|2026-12", plan.key)
        assertEquals(listOf("food"), plan.items.map { it.category.id })
        assertEquals(Money(320_000, "CLP"), plan.items.single().limit)
    }

    @Test
    fun presupuestos_categoriaConGastoEnDosMeses_cuentaElTerceroComoCero() {
        val movements = listOf(movement(3, 1, 100_000, categoryId = "transport"), movement(1, 1, 50_000, categoryId = "transport"))

        val plan = proposals(movements, currentBudgets = emptyList()).only<Proposal.BudgetPlan>().single()

        assertEquals(Money(50_000, "CLP"), plan.items.single().limit)
    }

    @Test
    fun presupuestos_categoriaArchivadaEIngresosFuera() {
        val movements = listOf(
            movement(2, 1, 10_000, categoryId = "old"), movement(1, 1, 10_000, categoryId = "old"),
            movement(2, 1, 10_000, categoryId = "salary", type = MovementType.INCOME),
            movement(1, 1, 10_000, categoryId = "salary", type = MovementType.INCOME),
        )

        assertTrue(proposals(movements, currentBudgets = emptyList()).only<Proposal.BudgetPlan>().isEmpty())
    }

    @Test
    fun presupuestos_mesSiguienteSoloEnLosUltimos7Dias() {
        val movements = listOf(movement(2, 1, 10_000), movement(1, 1, 10_000))

        // Diciembre tiene 31 días: el 23 faltan 8; el 24, 7.
        assertTrue(proposals(movements, at = today.withDayOfMonth(23), nextBudgets = emptyList()).only<Proposal.BudgetPlan>().isEmpty())
        val plan = proposals(movements, at = today.withDayOfMonth(24), nextBudgets = emptyList()).only<Proposal.BudgetPlan>().single()
        assertEquals(YearMonth.of(2027, 1), plan.month)
        assertEquals("budgets|2027-01", plan.key)
    }

    @Test
    fun presupuestos_sinDatosDelMes_noSePropone() {
        val movements = listOf(movement(2, 1, 10_000), movement(1, 1, 10_000))

        assertTrue(proposals(movements, currentBudgets = null).only<Proposal.BudgetPlan>().isEmpty())
        assertTrue(proposals(movements, at = today.withDayOfMonth(30), nextBudgets = null).only<Proposal.BudgetPlan>().isEmpty())
        assertTrue(proposals(movements, at = today.withDayOfMonth(30)).only<Proposal.BudgetPlan>().isEmpty())
    }

    @Test
    fun limitePropuesto_redondeoHaciaArriba() {
        assertEquals(320_000L, ProposalsCalculator.proposedLimit(955_000))
        assertEquals(32_000L, ProposalsCalculator.proposedLimit(95_535)) // USD: 318,45 → 320,00
        assertEquals(45L, ProposalsCalculator.proposedLimit(135))
        assertEquals(7L, ProposalsCalculator.proposedLimit(19)) // 6,33 → 7
        assertEquals(100_000L, ProposalsCalculator.proposedLimit(300_000))
        assertEquals(1_000_000L, ProposalsCalculator.proposedLimit(2_986_000)) // 995.334 → 1.000.000
    }

    // --- Ordenar categorías (RF-12, CA-07, CA-08) ---

    private fun uber(monthsAgo: Long, categoryId: String, tagId: String? = null, day: Int = 1, createdAt: Instant = Instant.EPOCH) =
        movement(monthsAgo, day, 5_000, "Uber", categoryId, tagId = tagId, createdAt = createdAt)

    @Test
    fun ordenar_docePorTresProponeMoverLosTres() {
        val habitual = (0L..3L).flatMap { m -> List(3) { uber(m, "transport", tagId = "t-app", day = it + 1) } }
        val outside = listOf(uber(2, "other"), uber(1, "other", day = 3), uber(0, "food"))

        val proposal = proposals(habitual + outside).only<Proposal.Recategorize>().single()

        assertEquals("transport", proposal.target.id)
        assertEquals("t-app", proposal.targetTagId)
        assertEquals(12, proposal.habitualCount)
        assertEquals(listOf(outside[2], outside[1], outside[0]), proposal.movements)
        assertEquals("recategorize|uber|EXPENSE|transport", proposal.key)
    }

    @Test
    fun ordenar_menosDel75PorCiento_noSePropone() {
        val movements = List(6) { uber(1, "transport", day = it + 1) } + List(4) { uber(2, "other", day = it + 1) }

        assertTrue(proposals(movements).only<Proposal.Recategorize>().isEmpty())
    }

    @Test
    fun ordenar_justo75PorCiento_seProponeYCon3Movimientos_no() {
        val atLimit = List(3) { uber(1, "transport", day = it + 1) } + uber(2, "other")
        val tooFew = List(2) { uber(1, "transport", day = it + 1) } + uber(2, "other")

        assertEquals(1, proposals(atLimit).only<Proposal.Recategorize>().size)
        assertTrue(proposals(tooFew).only<Proposal.Recategorize>().isEmpty())
    }

    @Test
    fun ordenar_habitualArchivada_noSePropone() {
        val movements = List(4) { uber(1, "old", day = it + 1) } + uber(2, "other")

        assertTrue(proposals(movements).only<Proposal.Recategorize>().isEmpty())
    }

    @Test
    fun ordenar_etiquetaDestino_archivadaOSinEtiqueta() {
        val archivedTag = List(4) { uber(1, "transport", tagId = "t-old", day = it + 1) } + uber(2, "other")
        val mostlyUntagged = List(3) { uber(1, "transport", day = it + 1) } + uber(1, "transport", tagId = "t-app", day = 9) + uber(2, "other")

        assertNull(proposals(archivedTag).only<Proposal.Recategorize>().single().targetTagId)
        assertNull(proposals(mostlyUntagged).only<Proposal.Recategorize>().single().targetTagId)
    }

    @Test
    fun ordenar_empateDeEtiquetas_ganaLaDelMasReciente() {
        val movements = listOf(
            uber(1, "transport", tagId = "t-app", day = 20),
            uber(1, "transport", tagId = null, day = 2),
            uber(2, "transport", tagId = "t-app", day = 1),
            uber(2, "transport", tagId = null, day = 3),
            uber(3, "other"),
        )

        assertEquals("t-app", proposals(movements).only<Proposal.Recategorize>().single().targetTagId)
    }

    @Test
    fun ordenar_noMezclaGastosEIngresos() {
        val movements = List(4) { uber(1, "transport", day = it + 1) } +
            movement(2, 1, 5_000, "Uber", "salary", type = MovementType.INCOME)

        assertTrue(proposals(movements).only<Proposal.Recategorize>().isEmpty())
    }

    // --- Orden y descartes (RF-03, RF-05, CA-09, CA-11) ---

    @Test
    fun orden_recurrentesPresupuestosYOrdenarPorAfectados() {
        val recurring = listOf(netflix(3), netflix(2), netflix(1))
        val fewOutside = List(4) { movement(1, it + 1, 1_000, "Copec", "transport") } + movement(2, 1, 1_000, "Copec", "other")
        val manyOutside = List(8) { uber(1, "transport", day = it + 1) } + listOf(uber(2, "other"), uber(3, "other"))

        val result = proposals(recurring + fewOutside + manyOutside, currentBudgets = emptyList())

        assertEquals(
            listOf("recurring|netflix|subs|2026-12", "budgets|2026-12", "recategorize|uber|EXPENSE|transport", "recategorize|copec|EXPENSE|transport"),
            result.map { it.key },
        )
    }

    @Test
    fun descartadas_noSalenYOtrasSi() {
        val movements = listOf(netflix(3), netflix(2), netflix(1)) +
            listOf(netflix(3, title = "Spotify"), netflix(2, title = "Spotify"), netflix(1, title = "Spotify"))

        val result = proposals(movements, dismissed = setOf("recurring|netflix|subs|2026-12", "recurring|netflix|subs|2026-11"))

        assertEquals(listOf("recurring|spotify|subs|2026-12"), result.map { it.key })
    }

    @Test
    fun sinDatosQueGenerenPropuestas_listaVacia() {
        assertTrue(proposals(listOf(movement(0, 1, 1_000))).isEmpty())
    }

    // --- Transferencias entre familias (021: CA-11) ---

    private fun Movement.asTransfer() = copy(transfer = TransferLink("tr", TransferDirection.OUT, "Casa", "f-2", linked = true, canManage = true))

    @Test
    fun transferencias_noSonRecurrentesNiSeOrdenan_peroCuentanParaElPresupuesto() {
        val transfers = listOf(netflix(1), netflix(2), netflix(3)).map { it.asTransfer() }
        assertTrue(proposals(transfers).none { it is Proposal.MissingRecurring || it is Proposal.Recategorize })
        assertTrue(proposals((List(12) { uber(1, "transport") } + uber(1, "food").asTransfer())).isEmpty())
        assertTrue(proposals(List(12) { uber(1, "transport").asTransfer() } + uber(1, "food")).isEmpty())

        val plan = proposals(transfers, currentBudgets = emptyList()).only<Proposal.BudgetPlan>().single()
        assertEquals(listOf("subs"), plan.items.map { it.category.id })
    }

    @Test
    fun recurrente_registradoEsteMesComoTransferencia_noSePropone() {
        assertTrue(proposals(listOf(netflix(1), netflix(2), netflix(3), netflix(0).asTransfer())).isEmpty())
    }

    // --- Transferencia frecuente que falta (RF-18, RF-19 de la 021, CA-28) ---

    private fun rent(
        monthsAgo: Long,
        day: Int = 5,
        amount: Long = 50_000,
        title: String = "Arriendo",
        to: String? = "f-2",
        direction: TransferDirection = TransferDirection.OUT,
        linked: Boolean = true,
    ) = movement(monthsAgo, day, amount, title, categoryId = "other").copy(
        transfer = TransferLink("tr-$monthsAgo", direction, "Casa", to, linked, canManage = to != null),
    )

    private fun missingTransfers(vararg movements: Movement, at: LocalDate = today, dismissed: Set<String> = emptySet()) =
        proposals(movements.toList(), at = at, dismissed = dismissed).only<Proposal.MissingTransfer>()

    @Test
    fun transferencia_tresMesesSinRegistrarEsteMes_seProponeConLosDatosDeLaUltima() {
        val proposal = missingTransfers(rent(3), rent(2, amount = 52_000), rent(1, day = 4, title = " ARRIENDO ")).single()

        assertEquals(
            Proposal.MissingTransfer(
                "transfer|arriendo|f-2|2026-12", "ARRIENDO", "Casa", "tr-1", Money(50_000, "CLP"), LocalDate.of(2026, 11, 4), 5,
            ),
            proposal,
        )
    }

    @Test
    fun transferencia_soloTrasTresDiasDeMargen() {
        val months = arrayOf(rent(3), rent(2), rent(1))

        assertTrue(missingTransfers(*months, at = today.withDayOfMonth(8)).isEmpty())
        assertEquals(1, missingTransfers(*months, at = today.withDayOfMonth(9)).size)
    }

    @Test
    fun transferencia_montoHastaEl10PorCiento_yLosTresMeses() {
        assertEquals(1, missingTransfers(rent(3, amount = 45_000), rent(2, amount = 55_000), rent(1)).size)
        assertTrue(missingTransfers(rent(3, amount = 44_999), rent(2), rent(1)).isEmpty())
        assertTrue(missingTransfers(rent(3), rent(1)).isEmpty())
        assertTrue(missingTransfers(rent(3), rent(2)).isEmpty())
    }

    @Test
    fun transferencia_enElDestinoSinAccesoOSeparada_noSePropone() {
        fun months(change: (Long) -> Movement) = missingTransfers(change(3), change(2), change(1))

        assertTrue(months { rent(it, direction = TransferDirection.IN) }.isEmpty())
        assertTrue(months { rent(it, to = null) }.isEmpty())
        assertTrue(months { rent(it, linked = false) }.isEmpty())
    }

    @Test
    fun transferencia_cadaDestinoCuentaPorSeparado() {
        val months = arrayOf(rent(3), rent(2), rent(1))

        assertTrue("Ya registrada", missingTransfers(*months, rent(0, day = 1)).isEmpty())
        assertEquals("Registrada a otra familia", 1, missingTransfers(*months, rent(0, day = 1, to = "f-3")).size)
        assertTrue("Repartida entre dos", missingTransfers(rent(3), rent(2, to = "f-3"), rent(1)).isEmpty())
    }

    @Test
    fun transferencia_descartada_noVuelveEseMes() {
        val months = arrayOf(rent(3), rent(2), rent(1))

        assertTrue(missingTransfers(*months, dismissed = setOf("transfer|arriendo|f-2|2026-12")).isEmpty())
        assertEquals(1, missingTransfers(*months, dismissed = setOf("transfer|arriendo|f-2|2026-11")).size)
    }

    @Test
    fun transferencia_vaTrasLosRecurrentes() {
        val movements = (1L..3L).flatMap { listOf(rent(it, day = 2), netflix(it)) }

        assertEquals(
            listOf("recurring|netflix|subs|2026-12", "transfer|arriendo|f-2|2026-12"),
            proposals(movements).map { it.key },
        )
    }
}
