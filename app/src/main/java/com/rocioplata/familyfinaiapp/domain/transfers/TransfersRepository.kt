package com.rocioplata.familyfinaiapp.domain.transfers

import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection

/**
 * Transferencias entre dos familias de la misma persona (021). Cada operación es una sola llamada que afecta a las dos
 * partes o a ninguna, requiere conexión y no tiene cola offline. Lo cambiado se aplica a los meses cargados de las dos
 * familias en `MovementsRepository`; aquí no se guarda nada.
 */
interface TransfersRepository {
    /** Registra las dos partes. No cambia el último medio de pago usado (CA-30). */
    suspend fun createTransfer(familyId: String, transfer: NewTransfer): TransferResult<Transfer>

    /** Las dos partes, para editarlas; [familyId] es la familia de la parte propia. */
    suspend fun transfer(familyId: String, transferId: String): TransferResult<Transfer>

    /**
     * La última que registró la persona entre [familyId] y [counterpartFamilyId] en ese sentido, visto desde [familyId], para
     * proponer sus datos (RF-15); nula si no hay ninguna.
     */
    suspend fun latestTransfer(
        familyId: String,
        counterpartFamilyId: String,
        direction: TransferDirection,
    ): TransferResult<Transfer?>

    /** Guarda solo lo modificado. Una edición sin cambios no llama al backend. */
    suspend fun editTransfer(familyId: String, transferId: String, changes: TransferChanges): TransferResult<Unit>

    suspend fun deleteTransfer(familyId: String, transferId: String): TransferResult<Unit>
}
