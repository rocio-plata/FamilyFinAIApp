package com.rocioplata.familyfinaiapp.domain.movements

import kotlinx.coroutines.flow.Flow
import java.time.YearMonth

/** Ver [MovementsRepository.changeMark]. */
data class ChangeMark(val epoch: Int)

interface MovementsRepository {
    /**
     * Datos vigentes de un mes de la familia: caché válida y, tras cada refresco o cambio correcto, los del
     * backend. Siempre ordenados por fecha descendente y `createdAt` descendente (RF-02).
     */
    fun movements(familyId: String, month: YearMonth): Flow<MovementsData>

    /**
     * Un movimiento buscado en los meses cargados (el backend no tiene consulta individual, BG-06); nulo si ya
     * no está (eliminado o desaparecido de un refresco).
     */
    fun movement(familyId: String, movementId: String): Flow<Movement?>

    /** Descarga el mes completo; nunca lanza por fallos de red o de servidor. */
    suspend fun refresh(familyId: String, month: YearMonth): MovementResult<Unit>

    /** Registra el movimiento y recuerda su medio de pago como el último usado (RF-07). */
    suspend fun createMovement(familyId: String, movement: NewMovement): MovementResult<Movement>

    /**
     * Incorpora un movimiento que se creó fuera de [createMovement] (al confirmar una sugerencia de IA, 015) como si
     * fuera un alta: lo añade al mes cargado de su fecha, o lo reemplaza si ya estaba por id, y recuerda su medio de
     * pago como el último usado. Sin sesión, o si se borró todo mientras tanto, no hace nada.
     */
    suspend fun recordCreated(familyId: String, movement: Movement)

    /** Marca que se toma antes de una llamada para no aplicar su resultado si la sesión termina mientras tanto. */
    suspend fun changeMark(): ChangeMark

    /**
     * Incorpora movimientos creados o editados fuera de este repositorio (las partes de una transferencia, 021), por
     * familia y todos a la vez: cada uno reemplaza al que tenga su id y se coloca en el mes de su fecha, si está cargado.
     * No cambia el último medio de pago usado. Si se borró todo después de [mark], no hace nada.
     */
    suspend fun applyExternal(movementsByFamily: Map<String, Movement>, mark: ChangeMark)

    /** Quita de los meses cargados las dos partes de una transferencia eliminada, con la misma regla de [mark]. */
    suspend fun removeTransfer(transferId: String, mark: ChangeMark)

    /**
     * Se eliminó [familyId]: en los meses cargados, las transferencias con ella pasan a ser movimientos normales de la otra
     * familia, sin esperar a un refresco (RF-08 de la 022). Misma regla de [mark].
     */
    suspend fun markCounterpartDeleted(familyId: String, mark: ChangeMark)

    /**
     * Guarda solo lo modificado: primero los datos y después la categoría (RF-10). Una edición sin cambios no
     * llama al backend.
     */
    suspend fun editMovement(familyId: String, movementId: String, changes: MovementChanges): MovementEditResult

    suspend fun deleteMovement(familyId: String, movementId: String): MovementResult<Unit>

    /** Último medio de pago que el usuario actual usó en esta familia, si lo hay (RF-07); no comprueba que siga activo. */
    suspend fun lastUsedPaymentMethodId(familyId: String): String?

    /** Borra los datos guardados y en memoria al terminar la sesión; no espera a la red. */
    suspend fun clear()

    /**
     * Olvida lo guardado y en memoria de las familias que no estén en [familyIds] (RF-23 de la 009) y no guarda nada
     * más de ellas hasta que vuelvan a estarlo; las demás no se tocan. No espera a la red.
     */
    suspend fun retainFamilies(familyIds: Set<String>)
}
