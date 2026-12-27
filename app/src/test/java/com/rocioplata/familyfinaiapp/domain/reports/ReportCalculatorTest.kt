package com.rocioplata.familyfinaiapp.domain.reports

import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.money.ChangeDirection
import com.rocioplata.familyfinaiapp.domain.money.ChangeOutcome
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.movements.TransferLink
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class ReportCalculatorTest {
    private var nextId = 0

    private val september = YearMonth.of(2026, 9)
    private val august = YearMonth.of(2026, 8)
    private val laterToday = LocalDate.of(2026, 12, 4)

    private val catalog = ReportCatalog(
        categories = listOf(
            category("food", "Comida", tags = listOf(tag("super", "Súper"), tag("resto", "Restaurante", TagStatus.DEPRECATED))),
            category("bus", "Transporte"),
            category("old", "Antigua", status = CategoryStatus.DEPRECATED),
            category("salary", "Sueldo", type = CategoryType.INCOME),
        ),
        paymentMethods = listOf(
            PaymentMethod("cash", "Efectivo", PaymentMethodStatus.ACTIVE),
            PaymentMethod("card", "Tarjeta", PaymentMethodStatus.DEPRECATED),
        ),
    )

    private fun tag(id: String, name: String, status: TagStatus = TagStatus.ACTIVE) = Tag(id, name, status, 0)

    private fun category(
        id: String,
        name: String,
        type: CategoryType = CategoryType.EXPENSE,
        status: CategoryStatus = CategoryStatus.ACTIVE,
        tags: List<Tag> = emptyList(),
    ) = Category(id = id, type = type, name = name, icon = null, status = status, tags = tags)

    private fun movement(
        amount: Long,
        category: String = "food",
        tag: String? = null,
        method: String? = "cash",
        date: String = "2026-09-10",
        type: MovementType = MovementType.EXPENSE,
        currency: String = "CLP",
    ) = Movement(
        id = "m-${nextId++}", type = type, amount = Money(amount, currency), categoryId = category, tagId = tag,
        paymentMethodId = method, title = "x", note = null, date = LocalDate.parse(date), recordedBy = "u-1",
        createdAt = Instant.EPOCH,
    )

    private fun report(
        movements: List<Movement>,
        compared: List<Movement>? = emptyList(),
        query: ReportQuery = ReportQuery(),
        month: YearMonth = september,
        comparedMonth: YearMonth = august,
        today: LocalDate = laterToday,
    ): Report {
        val result = ReportCalculator.report(month, movements, comparedMonth, compared, query, catalog, today, "CLP")
        return (result as ReportResult.Valid).report
    }

    private fun clp(amount: Long) = Money(amount, "CLP")

    private val mixed = listOf(
        movement(60_000, "food", "super", "cash"),
        movement(30_000, "food", "resto", "card"),
        movement(10_000, "bus", method = null),
        movement(5_000, "gone", "ghost", "lost"),
        movement(900_000, "salary", type = MovementType.INCOME),
    )

    // --- Grupos y totales (RF-01, RF-03, CA-03) ---

    @Test
    fun cadaAgrupacion_sumaElTotal_soloConElTipoElegido() {
        ReportGrouping.entries.forEach { grouping ->
            val report = report(mixed, query = ReportQuery(grouping = grouping))

            assertEquals(clp(105_000), report.total)
            assertEquals(grouping.name, 105_000L, report.groups.sumOf { it.amount.amountMinor })
        }
    }

    @Test
    fun porCategoria_ordenaPorMontoYAgrupaLoDesconocido() {
        val groups = report(mixed).groups

        assertEquals(
            listOf(GroupKey.OfCategory("food"), GroupKey.OfCategory("bus"), GroupKey.Unavailable),
            groups.map { it.key },
        )
        assertEquals(listOf(clp(90_000), clp(10_000), clp(5_000)), groups.map { it.amount })
        assertEquals(listOf("85.7", "9.5", "4.8").map(::BigDecimal), groups.map { it.share })
        assertNull(groups.last().name)
    }

    @Test
    fun porEtiqueta_separaSinEtiquetaYMarcaLasArchivadas() {
        val groups = report(mixed, query = ReportQuery(grouping = ReportGrouping.TAG)).groups

        assertEquals(
            listOf(GroupKey.OfTag("food", "super"), GroupKey.OfTag("food", "resto"), GroupKey.NoTag, GroupKey.Unavailable),
            groups.map { it.key },
        )
        assertEquals("Comida", groups[0].categoryName)
        assertEquals(listOf(false, true, false, false), groups.map { it.isArchived })
    }

    @Test
    fun porMedioDePago_separaSinMedio() {
        val groups = report(mixed, query = ReportQuery(grouping = ReportGrouping.PAYMENT_METHOD)).groups

        assertEquals(
            listOf(
                GroupKey.OfPaymentMethod("cash"),
                GroupKey.OfPaymentMethod("card"),
                GroupKey.NoPaymentMethod,
                GroupKey.Unavailable,
            ),
            groups.map { it.key },
        )
        assertEquals(listOf(false, true, false, false), groups.map { it.isArchived })
    }

    @Test
    fun aIgualMonto_ordenaPorNombreYDejaLoSinNombreAlFinal() {
        val groups = report(
            listOf(movement(100, "gone"), movement(100, "bus"), movement(100, "food"), movement(100, "old")),
        ).groups

        assertEquals(listOf("Antigua", "Comida", "Transporte", null), groups.map { it.name })
        assertTrue(groups.first().isArchived)
    }

    // --- Filtros (RF-04, CA-04) ---

    @Test
    fun filtros_basteUnoDentroDelFiltro_yTodosEntreFiltros() {
        val movements = listOf(
            movement(1, "food", method = "cash"),
            movement(2, "bus", method = "cash"),
            movement(4, "food", method = "card"),
            movement(8, "old", method = "cash"),
        )
        val query = ReportQuery(
            filters = ReportFilters(categoryIds = setOf("food", "bus"), paymentMethodIds = setOf("cash")),
        )

        assertEquals(clp(3), report(movements, query = query).total)
        assertEquals(clp(15), report(movements).total)
    }

    @Test
    fun filtroDeSinEtiquetaYSinMedio_seCombinaConValores() {
        val query = ReportQuery(filters = ReportFilters(tagIds = setOf(null, "super")))
        assertEquals(clp(70_000), report(mixed, query = query).total)

        val noMethod = ReportQuery(filters = ReportFilters(paymentMethodIds = setOf(null)))
        assertEquals(clp(10_000), report(mixed, query = noMethod).total)
    }

    @Test
    fun filtrosSinCoincidencias_seDistinguenDelMesVacio() {
        val query = ReportQuery(filters = ReportFilters(categoryIds = setOf("old")))

        val filtered = report(mixed, query = query)
        assertTrue(filtered.isFilterEmpty)
        assertEquals(false, filtered.isMonthEmpty)

        val empty = report(emptyList(), query = query)
        assertTrue(empty.isMonthEmpty)
        assertEquals(false, empty.isFilterEmpty)
        assertEquals(clp(0), empty.total)
        assertTrue(empty.groups.isEmpty())
    }

    @Test
    fun movimientosDeUnGrupo_sonLosQueSumanSuMonto() {
        ReportGrouping.entries.forEach { grouping ->
            val query = ReportQuery(grouping = grouping, filters = ReportFilters(paymentMethodIds = setOf("cash", "lost")))
            val report = report(mixed, query = query)

            report.groups.forEach { group ->
                val listed = ReportCalculator.movementsOf(mixed, query, catalog, group.key)
                assertEquals(group.amount.amountMinor, listed.sumOf { it.amount.amountMinor })
            }
            val all = ReportCalculator.movementsOf(mixed, query, catalog, group = null)
            assertEquals(report.total.amountMinor, all.sumOf { it.amount.amountMinor })
        }
    }

    // --- Monedas y montos grandes ---

    @Test
    fun montosGrandes_noPierdenPrecision() {
        val report = report(listOf(movement(4_000_000_000_000_000, "food"), movement(4_000_000_000_000_001, "bus")))

        assertEquals(clp(8_000_000_000_000_001), report.total)
        assertEquals(BigDecimal("50.0"), report.groups.first().share)
    }

    @Test
    fun monedasMezcladasOSinMoneda_noSuman() {
        val mixedCurrencies = ReportCalculator.report(
            september, listOf(movement(1), movement(1, currency = "USD")), august, null, ReportQuery(), catalog,
            laterToday, "CLP",
        )
        val unknown = ReportCalculator.report(
            september, emptyList(), august, null, ReportQuery(), catalog, laterToday, null,
        )

        assertEquals(ReportResult.MixedCurrencies, mixedCurrencies)
        assertEquals(ReportResult.UnknownCurrency, unknown)
    }

    // --- Comparación (RF-06, CA-06, CA-07) ---

    @Test
    fun comparacion_totalYGrupos_conLosQueSoloEstanEnUnMes() {
        val report = report(
            movements = listOf(movement(150, "food"), movement(20, "old")),
            compared = listOf(movement(100, "food", date = "2026-08-10"), movement(40, "bus", date = "2026-08-10")),
        )

        val total = (report.comparison as ComparisonStatus.Available).total
        assertEquals(clp(30), total.difference)
        assertEquals(BigDecimal("21.4"), total.variation?.percent)
        assertEquals(ChangeOutcome.UNFAVORABLE, total.variation?.outcome)

        val byKey = report.groups.associateBy { it.key }
        val food = byKey.getValue(GroupKey.OfCategory("food")).comparison!!
        assertEquals(BigDecimal("50.0"), food.variation?.percent)
        val bus = byKey.getValue(GroupKey.OfCategory("bus"))
        assertEquals(clp(0), bus.amount)
        assertEquals(clp(-40), bus.comparison?.difference)
        assertEquals(BigDecimal("-100.0"), bus.comparison?.variation?.percent)
        // Sin base: hay diferencia pero no porcentaje.
        val new = byKey.getValue(GroupKey.OfCategory("old")).comparison!!
        assertEquals(clp(20), new.difference)
        assertNull(new.variation)
        assertEquals(ChangeDirection.UP, new.direction)
        assertEquals(ChangeOutcome.UNFAVORABLE, new.outcome)
    }

    @Test
    fun comparacion_sinCambio_esNeutra() {
        val report = report(listOf(movement(100)), listOf(movement(100, date = "2026-08-10")))

        val variation = (report.comparison as ComparisonStatus.Available).total.variation
        assertEquals(ChangeDirection.UNCHANGED, variation?.direction)
        assertEquals(ChangeOutcome.NEUTRAL, variation?.outcome)
    }

    @Test
    fun comparacion_deIngresosQueSuben_esFavorable() {
        val salary = movement(200, "salary", type = MovementType.INCOME)
        val before = movement(100, "salary", type = MovementType.INCOME, date = "2026-08-10")

        val report = report(listOf(salary), listOf(before), ReportQuery(type = MovementType.INCOME))

        val variation = (report.comparison as ComparisonStatus.Available).total.variation
        assertEquals(ChangeOutcome.FAVORABLE, variation?.outcome)
    }

    @Test
    fun comparacion_aplicaLosFiltrosALosDosMeses() {
        val report = report(
            movements = listOf(movement(10, method = "cash"), movement(99, method = "card")),
            compared = listOf(movement(5, method = "cash"), movement(77, method = "card")),
            query = ReportQuery(filters = ReportFilters(paymentMethodIds = setOf("cash"))),
        )

        assertEquals(clp(5), (report.comparison as ComparisonStatus.Available).total.compared)
    }

    @Test
    fun conElMesEnCurso_losDosMesesSeCortanHoy_yElDesgloseSigueCompleto() {
        // El mes elegido es pasado y el comparado es el en curso.
        val report = report(
            movements = listOf(movement(10, date = "2026-09-04"), movement(500, date = "2026-09-05")),
            compared = listOf(movement(20, date = "2026-12-04")),
            comparedMonth = YearMonth.of(2026, 12),
        )

        val comparison = report.comparison as ComparisonStatus.Available
        assertEquals(4, comparison.lastDay)
        assertEquals(clp(10), comparison.total.current)
        assertEquals(clp(20), comparison.total.compared)
        assertEquals(clp(510), report.total)
        assertEquals(clp(510), report.groups.single().amount)
    }

    @Test
    fun el31FrenteAUnMesCorto_cuentaElMesAnteriorCompleto() {
        val report = report(
            movements = listOf(movement(1, date = "2026-12-31")),
            compared = listOf(movement(7, date = "2026-11-30")),
            month = YearMonth.of(2026, 12),
            comparedMonth = YearMonth.of(2026, 11),
            today = LocalDate.of(2026, 12, 31),
        )

        assertEquals(clp(7), (report.comparison as ComparisonStatus.Available).total.compared)
    }

    @Test
    fun entreMesesPasados_seComparanCompletos() {
        val report = report(
            movements = listOf(movement(10, date = "2026-09-30")),
            compared = listOf(movement(5, date = "2026-08-31")),
        )

        val comparison = report.comparison as ComparisonStatus.Available
        assertNull(comparison.lastDay)
        assertEquals(clp(5), comparison.total.compared)
    }

    @Test
    fun sinDatosOConOtraMonedaEnElComparado_noHayComparacion() {
        val missing = report(listOf(movement(1)), compared = null)
        val other = report(listOf(movement(1)), compared = listOf(movement(1, currency = "USD")))

        assertEquals(ComparisonStatus.NoData, missing.comparison)
        assertNull(missing.groups.single().comparison)
        assertEquals(ComparisonStatus.OtherCurrency, other.comparison)
        assertNull(other.groups.single().comparison)
    }

    // --- Serie mensual (RF-07, CA-08) ---

    @Test
    fun serie_distingueMesVacioDeSinDatosYDeOtraMoneda() {
        val months = (8..12).map { YearMonth.of(2026, it) }
        val data = mapOf(
            months[0] to listOf(movement(10, "food"), movement(99, "bus")),
            months[1] to emptyList(),
            months[2] to null,
            months[3] to listOf(movement(1, currency = "USD")),
            months[4] to listOf(movement(3, "food")),
        )
        val query = ReportQuery(filters = ReportFilters(categoryIds = setOf("food")))

        val points = ReportCalculator.trend(months, data, query, "CLP", laterToday)

        assertEquals(months, points.map { it.month })
        assertEquals(
            listOf(
                TrendValue.Amount(clp(10)),
                TrendValue.Amount(clp(0)),
                TrendValue.NoData,
                TrendValue.OtherCurrency,
                TrendValue.Amount(clp(3)),
            ),
            points.map { it.value },
        )
        assertEquals(listOf(false, false, false, false, true), points.map { it.isPartial })
    }

    @Test
    fun transferencia_cuentaEnElTotalYEnSuCategoria() {
        val out = movement(7_000, "food").copy(transfer = TransferLink("tr", TransferDirection.OUT, "Casa", "f-2", linked = true, canManage = true))
        val report = report(listOf(movement(3_000, "food"), out))
        assertEquals(clp(10_000), report.total)
        assertEquals(clp(10_000), report.groups.single().amount)
    }
}
