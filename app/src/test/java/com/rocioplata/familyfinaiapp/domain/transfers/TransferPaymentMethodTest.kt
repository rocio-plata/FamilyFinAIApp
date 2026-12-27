package com.rocioplata.familyfinaiapp.domain.transfers

import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** CA-30: qué medio se propone en cada parte de una transferencia. */
class TransferPaymentMethodTest {
    private val cash = PaymentMethod("cash", "Efectivo", PaymentMethodStatus.ACTIVE)
    private val transfer = PaymentMethod("transfer", "Transferencia", PaymentMethodStatus.ACTIVE)

    private fun propose(vararg methods: PaymentMethod, lastUsed: String? = null) =
        TransferPaymentMethod.propose(methods.toList(), lastUsed)

    @Test
    fun transferenciaActiva_seProponeAntesQueElUltimoUsado() {
        assertEquals("transfer", propose(cash, transfer, lastUsed = "cash"))
    }

    @Test
    fun mayusculasYEspacios_noImportan() {
        assertEquals("transfer", propose(cash, transfer.copy(name = " TRANSFERENCIA ")))
    }

    @Test
    fun renombradaOArchivada_seProponeElUltimoUsado() {
        assertEquals("cash", propose(cash, transfer.copy(name = "Transferencia banco"), lastUsed = "cash"))
        assertEquals("cash", propose(cash, transfer.copy(status = PaymentMethodStatus.DEPRECATED), lastUsed = "cash"))
    }

    @Test
    fun sinTransferenciaNiUltimoUsadoActivo_noProponeNinguno() {
        assertNull(propose(cash))
        assertNull(propose(cash, lastUsed = "ya-no-existe"))
        assertNull(propose(cash.copy(status = PaymentMethodStatus.DEPRECATED), lastUsed = "cash"))
        assertNull(propose())
    }
}
