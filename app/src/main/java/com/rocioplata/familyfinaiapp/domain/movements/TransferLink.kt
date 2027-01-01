package com.rocioplata.familyfinaiapp.domain.movements

/** Sentido visto desde la familia del movimiento: `OUT` si sale dinero de ella (gasto), `IN` si entra (ingreso). */
enum class TransferDirection { OUT, IN }

/**
 * Datos de la transferencia entre familias de la que un movimiento es una de las dos partes (021, RF-06). Los envía el
 * backend, porque quien solo está en una de las familias no conoce la otra.
 */
data class TransferLink(
    val id: String,
    val direction: TransferDirection,
    val counterpartFamilyName: String,
    /** Nulo si la persona no pertenece a la otra familia. */
    val counterpartFamilyId: String?,
    /** Las dos partes siguen unidas; si no, cada una es un movimiento más de su familia (RF-12). */
    val linked: Boolean,
    /** La persona puede editarla o eliminarla (RF-09 a RF-11). */
    val canManage: Boolean,
    /** La otra familia se eliminó: [counterpartFamilyName] es el nombre que tenía (RF-08 de la 022). */
    val counterpartFamilyDeleted: Boolean = false,
) {
    /** Sin el nombre de la otra familia. */
    override fun toString(): String =
        "TransferLink(id=$id, direction=$direction, linked=$linked, canManage=$canManage)"
}
