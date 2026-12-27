package com.rocioplata.familyfinaiapp.domain.transfers

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.CategoryChange
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.NoteUpdate
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import java.time.LocalDate

/** `OWN`: la familia desde la que se hace la operación; `COUNTERPART`: la otra. */
enum class TransferSide { OWN, COUNTERPART }

/** Las dos partes de una transferencia entre familias (021): un gasto en el origen y un ingreso en el destino. */
data class Transfer(val id: String, val own: Movement, val counterpart: Movement) {
    override fun toString(): String = "Transfer(id=$id)"
}

/** Lo que cada familia pone en su parte (RF-03). */
data class TransferSideInput(val categoryId: String, val tagId: String?, val paymentMethodId: String)

/**
 * Datos de un alta (RF-02 a RF-05). El [id] lo genera la app y se conserva al reintentar: repetir lo mismo con el mismo
 * id no crea otra transferencia (CA-08).
 */
data class NewTransfer(
    val id: String,
    /** Visto desde la familia que registra. */
    val direction: TransferDirection,
    val counterpartFamilyId: String,
    val amount: Money,
    val title: String,
    val note: String?,
    val date: LocalDate,
    val own: TransferSideInput,
    val counterpart: TransferSideInput,
) {
    /** Sin concepto, observaciones ni monto. */
    override fun toString(): String = "NewTransfer(id=$id, direction=$direction)"
}

/** Lo que cambió en una de las partes; lo que es nulo no se envía y se conserva, aunque esté archivado. */
data class TransferSideChange(val category: CategoryChange? = null, val paymentMethodId: String? = null) {
    val isEmpty: Boolean get() = category == null && paymentMethodId == null
}

/** Solo lo modificado en una edición (RF-09): los datos comunes van a las dos partes y cada lado, solo a la suya. */
data class TransferChanges(
    val amount: Money? = null,
    val title: String? = null,
    val note: NoteUpdate = NoteUpdate.Unchanged,
    /** Solo se informa si cambió el día. */
    val date: LocalDate? = null,
    val own: TransferSideChange = TransferSideChange(),
    val counterpart: TransferSideChange = TransferSideChange(),
) {
    val isEmpty: Boolean
        get() = amount == null && title == null && note == NoteUpdate.Unchanged && date == null &&
            own.isEmpty && counterpart.isEmpty

    /** Sin concepto, observaciones ni monto. */
    override fun toString(): String = "TransferChanges(isEmpty=$isEmpty)"
}
