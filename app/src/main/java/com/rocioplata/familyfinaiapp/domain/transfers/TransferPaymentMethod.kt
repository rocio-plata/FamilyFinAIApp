package com.rocioplata.familyfinaiapp.domain.transfers

import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus

/** Medio de pago que se propone en cada parte de una transferencia (P-10, CA-30). */
object TransferPaymentMethod {
    /** Nombre del medio que el backend crea en cada familia: es un dato, no un texto de la interfaz. */
    private const val DEFAULT_NAME = "Transferencia"

    /** El activo llamado «Transferencia»; si no lo hay, el último usado si sigue activo; si no, ninguno. */
    fun propose(methods: List<PaymentMethod>, lastUsedId: String?): String? {
        val active = methods.filter { it.status == PaymentMethodStatus.ACTIVE }
        val proposed = active.firstOrNull { it.name.trim().equals(DEFAULT_NAME, ignoreCase = true) }
            ?: active.firstOrNull { it.id == lastUsedId }
        return proposed?.id
    }
}
