package com.rocioplata.familyfinaiapp.domain.dashboard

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

class DashboardCalculatorTest {
    private var nextId = 0

    private fun movement(type: MovementType, amount: Long, currency: String = "CLP", categoryId: String = "c-1", paymentMethodId: String? = "p-1") =
        Movement(
            id = "m-${nextId++}", type = type, amount = Money(amount, currency), categoryId = categoryId, tagId = null,
            paymentMethodId = paymentMethodId, title = "x", note = null, date = LocalDate.of(2026, 10, 5), recordedBy = "u-1",
            createdAt = Instant.EPOCH,
        )

    private fun expense(amount: Long, currency: String = "CLP") = movement(MovementType.EXPENSE, amount, currency)
    private fun income(amount: Long, currency: String = "CLP") = movement(MovementType.INCOME, amount, currency)

    private fun totals(movements: List<Movement>, familyCurrency: String? = "CLP"): MonthTotals =
        (DashboardCalculator.monthTotals(movements, familyCurrency) as MonthTotalsResult.Valid).totals

    private fun pct(text: String) = BigDecimal(text)

    // --- Totales y disponible (RF-02, CA-03) ---

    @Test
    fun totales_conLosDatosDeLaSpec() {
        val result = totals(listOf(income(1_850_000), expense(425_800), expense(694_650)))

        assertEquals(Money(1_850_000, "CLP"), result.income)
        assertEquals(Money(1_120_450, "CLP"), result.expenses)
        assertEquals(Money(729_550, "CLP"), result.available)
    }

    @Test
    fun totalOf_devuelveElTotalDelTipo() {
        val result = totals(listOf(income(1_000), expense(300)))

        assertEquals(Money(1_000, "CLP"), result.totalOf(MovementType.INCOME))
        assertEquals(Money(300, "CLP"), result.totalOf(MovementType.EXPENSE))
    }

    @Test
    fun disponible_conMasGastosQueIngresos_esNegativo() {
        val result = totals(listOf(income(500_000), expense(800_000)))

        assertEquals(Money(-300_000, "CLP"), result.available)
    }

    @Test
    fun cadaTipoSumaSoloSusMovimientos() {
        val result = totals(listOf(income(10), income(20), expense(1), expense(2), expense(3)))

        assertEquals(Money(30, "CLP"), result.income)
        assertEquals(Money(6, "CLP"), result.expenses)
    }

    @Test
    fun mesVacio_conMonedaDeLaFamilia_esTodoCero() {
        val result = totals(emptyList(), familyCurrency = "USD")

        assertEquals(Money(0, "USD"), result.income)
        assertEquals(Money(0, "USD"), result.expenses)
        assertEquals(Money(0, "USD"), result.available)
        assertNull(result.percentOfIncome(MovementType.EXPENSE))
    }

    @Test
    fun mesVacio_sinMonedaConocida_noSePuedeTotalizar() {
        assertEquals(MonthTotalsResult.UnknownCurrency, DashboardCalculator.monthTotals(emptyList(), null))
    }

    @Test
    fun conMovimientos_laMonedaEsLaDeLosMovimientos_auncuandoNoSeaLaDeLaFamilia() {
        val result = totals(listOf(income(5_000, "USD"), expense(1_250, "USD")), familyCurrency = "CLP")

        assertEquals(Money(3_750, "USD"), result.available)
    }

    @Test
    fun conMovimientos_noHaceFaltaLaMonedaDeLaFamilia() {
        val result = totals(listOf(expense(100)), familyCurrency = null)

        assertEquals(Money(100, "CLP"), result.expenses)
    }

    @Test
    fun monedasMezcladas_noSeSuman() {
        val result = DashboardCalculator.monthTotals(listOf(expense(100, "CLP"), expense(100, "USD")), "CLP")

        assertEquals(MonthTotalsResult.MixedCurrencies, result)
    }

    @Test
    fun usdConCentavos_sumaExacta() {
        val result = totals(listOf(income(100_000, "USD"), expense(33_333, "USD"), expense(1, "USD")))

        assertEquals(Money(66_666, "USD"), result.available)
        assertEquals(Money(33_334, "USD"), result.expenses)
    }

    @Test
    fun importesDeDoceDigitos_sumanSinPerderPrecision() {
        val big = 999_999_999_999L
        val result = totals(listOf(income(big), income(big), expense(big)))

        assertEquals(Money(2 * big, "CLP"), result.income)
        assertEquals(Money(big, "CLP"), result.available)
    }

    // --- Porcentaje gastos sobre ingresos (RF-05, CA-06) ---

    @Test
    fun porcentaje_conLosDatosDeLaSpec_esSesentaComaSeis_enGastosYCien_enIngresos() {
        val result = totals(listOf(income(1_850_000), expense(1_120_450)))

        assertEquals(pct("60.6"), result.percentOfIncome(MovementType.EXPENSE))
        assertEquals(pct("100.0"), result.percentOfIncome(MovementType.INCOME))
    }

    @Test
    fun porcentaje_sinIngresos_noSeMuestraParaNingunTipo() {
        val result = totals(listOf(expense(100_000)))

        assertNull(result.percentOfIncome(MovementType.EXPENSE))
        assertNull(result.percentOfIncome(MovementType.INCOME))
    }

    @Test
    fun porcentaje_sinGastos_esCeroComaCero() {
        val result = totals(listOf(income(100_000)))

        assertEquals(pct("0.0"), result.percentOfIncome(MovementType.EXPENSE))
    }

    @Test
    fun porcentaje_puedeSuperarElCien() {
        assertEquals(pct("200.0"), totals(listOf(income(500), expense(1_000))).percentOfIncome(MovementType.EXPENSE))
        assertEquals(pct("160.0"), totals(listOf(income(500), expense(800))).percentOfIncome(MovementType.EXPENSE))
    }

    @Test
    fun porcentaje_redondeaMitadHaciaArriba_aUnDecimal() {
        // 1 / 2000 = 0,05 % -> 0,1 ; 1 / 3000 = 0,0333 % -> 0,0 ; 1 / 8 = 12,5 % exacto.
        assertEquals(pct("0.1"), totals(listOf(income(2_000), expense(1))).percentOfIncome(MovementType.EXPENSE))
        assertEquals(pct("0.0"), totals(listOf(income(3_000), expense(1))).percentOfIncome(MovementType.EXPENSE))
        assertEquals(pct("12.5"), totals(listOf(income(8), expense(1))).percentOfIncome(MovementType.EXPENSE))
        // 2 / 3 = 66,666...% -> 66,7.
        assertEquals(pct("66.7"), totals(listOf(income(3), expense(2))).percentOfIncome(MovementType.EXPENSE))
    }

    @Test
    fun porcentaje_siempreTieneUnDecimal_yEsExactoConImportesGrandes() {
        val big = 999_999_999_999L
        val result = totals(listOf(income(big), expense(big - 1)))

        assertEquals(1, result.percentOfIncome(MovementType.EXPENSE)?.scale())
        assertEquals(1, result.percentOfIncome(MovementType.INCOME)?.scale())
        // (big - 1) * 100 / big = 99,9999999999 % -> 100,0 al redondear a un decimal.
        assertEquals(pct("100.0"), result.percentOfIncome(MovementType.EXPENSE))
    }

    @Test
    fun porcentaje_usaLaUnidadMenor_porLoQueLaMonedaNoCambiaElResultado() {
        val clp = totals(listOf(income(1_000), expense(250)))
        val usd = totals(listOf(income(1_000, "USD"), expense(250, "USD")))

        assertEquals(clp.percentOfIncome(MovementType.EXPENSE), usd.percentOfIncome(MovementType.EXPENSE))
        assertEquals(pct("25.0"), usd.percentOfIncome(MovementType.EXPENSE))
    }

    @Test
    fun elDominioNoDependeDeAndroid() {
        val sources = java.io.File("src/main/java/com/rocioplata/familyfinaiapp/domain/dashboard")
            .walkTopDown().filter { it.extension == "kt" }.toList()

        assertTrue(sources.isNotEmpty())
        sources.forEach { file ->
            val forbidden = file.readLines().filter { it.startsWith("import android") || it.startsWith("import io.ktor") }
            assertTrue("${file.name} importa ${forbidden}", forbidden.isEmpty())
        }
    }

    // --- Por medio de pago (RF-16 a RF-18, CA-19, CA-20) ---

    private fun method(id: String, status: PaymentMethodStatus = PaymentMethodStatus.ACTIVE) = PaymentMethod(id, "Medio $id", status)

    private fun spent(amount: Long, methodId: String?) = movement(MovementType.EXPENSE, amount, paymentMethodId = methodId)

    private fun byMethod(movements: List<Movement>, methods: List<PaymentMethod>, type: MovementType = MovementType.EXPENSE) =
        DashboardCalculator.paymentMethodBreakdown(movements, methods, type, "CLP")

    private fun PaymentMethodBreakdown.ids() = entries.map { it.method?.id }

    @Test
    fun medios_cadaUnoSumaSusMovimientosDelTipo() {
        val result = byMethod(
            listOf(spent(100, "a"), spent(250, "a"), spent(40, "b"), movement(MovementType.INCOME, 9_000, paymentMethodId = "a")),
            listOf(method("a"), method("b")),
        )

        assertEquals(listOf<String?>("a", "b"), result.ids())
        assertEquals(Money(350, "CLP"), result.entries[0].amount)
        assertEquals(Money(40, "CLP"), result.entries[1].amount)
        assertEquals(Money(390, "CLP"), result.total)
    }

    @Test
    fun medios_conIngresosActivos_sumanSoloIngresos() {
        val result = byMethod(
            listOf(spent(100, "a"), movement(MovementType.INCOME, 9_000, paymentMethodId = "b")),
            listOf(method("a"), method("b")),
            MovementType.INCOME,
        )

        assertEquals(Money(0, "CLP"), result.entries[0].amount)
        assertEquals(Money(9_000, "CLP"), result.entries[1].amount)
        assertEquals(Money(9_000, "CLP"), result.total)
    }

    @Test
    fun medios_activoSinMovimientos_apareceEnCero() {
        val result = byMethod(listOf(spent(100, "a")), listOf(method("a"), method("b")))

        assertEquals(listOf<String?>("a", "b"), result.ids())
        assertEquals(Money(0, "CLP"), result.entries[1].amount)
        assertTrue(!result.entries[1].hasAmount)
    }

    @Test
    fun medios_siguenElOrdenDeLaLista_noElDelMonto() {
        val result = byMethod(listOf(spent(900, "c"), spent(1, "a")), listOf(method("c"), method("b"), method("a")))

        assertEquals(listOf<String?>("c", "b", "a"), result.ids())
    }

    @Test
    fun medios_archivadoConMonto_vaAlFinalYMarcado() {
        val result = byMethod(
            listOf(spent(500, "old"), spent(10, "b")),
            listOf(method("old", PaymentMethodStatus.DEPRECATED), method("a"), method("b")),
        )

        assertEquals(listOf<String?>("a", "b", "old"), result.ids())
        assertTrue(result.entries.last().isArchived)
        assertTrue(!result.entries.first().isArchived)
    }

    @Test
    fun medios_archivadoSinMonto_noAparece() {
        val result = byMethod(
            listOf(spent(10, "a"), movement(MovementType.INCOME, 700, paymentMethodId = "old")),
            listOf(method("old", PaymentMethodStatus.DEPRECATED), method("a")),
        )

        // Solo tiene un ingreso: con gastos activos no tiene monto.
        assertEquals(listOf<String?>("a"), result.ids())
    }

    @Test
    fun medios_movimientoSinMedio_sumaEnSinMedioDePagoAlFinal() {
        val result = byMethod(
            listOf(spent(100, "a"), spent(30, null), spent(20, null)),
            listOf(method("a"), method("old", PaymentMethodStatus.DEPRECATED)),
        )

        assertEquals(listOf<String?>("a", null), result.ids())
        assertTrue(result.entries.last().isUnassigned)
        assertEquals(Money(50, "CLP"), result.entries.last().amount)
    }

    @Test
    fun medios_sinMovimientosSinMedio_noHayTarjetaSinMedio() {
        val result = byMethod(listOf(spent(100, "a")), listOf(method("a")))

        assertTrue(result.entries.none { it.isUnassigned })
    }

    @Test
    fun medios_sinMovimientosVaciaElMes() {
        val result = byMethod(emptyList(), listOf(method("a"), method("b"), method("old", PaymentMethodStatus.DEPRECATED)))

        assertEquals(listOf<String?>("a", "b"), result.ids())
        assertEquals(Money(0, "CLP"), result.total)
        assertTrue(result.entries.none { it.hasAmount })
        assertEquals(2, result.count)
    }

    @Test
    fun medios_sinMediosNiMovimientos_noTieneTarjetas() {
        val result = byMethod(emptyList(), emptyList())

        assertEquals(0, result.count)
        assertEquals(Money(0, "CLP"), result.total)
    }

    @Test
    fun medios_laSumaDeLasTarjetasEsElTotal_conDatosAlDia() {
        val movements = listOf(spent(100, "a"), spent(250, "old"), spent(40, null), spent(5, "b"))
        val result = byMethod(movements, listOf(method("a"), method("b"), method("old", PaymentMethodStatus.DEPRECATED)))

        assertEquals(result.total, Money(result.entries.sumOf { it.amount.amountMinor }, "CLP"))
        assertEquals(Money(395, "CLP"), result.total)
    }

    @Test
    fun medios_movimientoDeUnMedioQueNoEstaEnLaLista_cuentaEnElTotalSinTarjeta() {
        val result = byMethod(listOf(spent(100, "a"), spent(70, "desconocido")), listOf(method("a")))

        assertEquals(listOf<String?>("a"), result.ids())
        assertEquals(Money(170, "CLP"), result.total)
    }

    @Test
    fun transferencias_cuentanComoGastoEIngresoNormales() {
        val link = TransferLink("tr", TransferDirection.OUT, "Casa", "f-2", linked = true, canManage = true)
        val out = expense(300).copy(transfer = link)
        val incoming = income(500).copy(transfer = link.copy(direction = TransferDirection.IN))

        val result = totals(listOf(expense(100), out, incoming))

        assertEquals(Money(400, "CLP"), result.expenses)
        assertEquals(Money(500, "CLP"), result.income)
    }
}
