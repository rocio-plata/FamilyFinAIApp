package com.rocioplata.familyfinaiapp.data.transfers

import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.movements.ChangeMark
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferChanges
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.domain.transfers.TransfersRepository
import kotlinx.coroutines.flow.first

/**
 * Sin estado propio, nada que vaciar al terminar la sesión: la [ChangeMark] se toma antes de cada llamada y descarta la
 * respuesta que llega cuando la sesión ya es otra.
 */
class TransfersRepositoryImpl(
    private val remote: TransfersRemoteDataSource,
    private val movements: MovementsRepository,
    private val connectivity: ConnectivityObserver,
) : TransfersRepository {
    override suspend fun createTransfer(familyId: String, transfer: NewTransfer): TransferResult<Transfer> = online {
        val mark = movements.changeMark()
        val result = remote.create(familyId, transfer)
        if (result is TransferResult.Success) apply(familyId, transfer.counterpartFamilyId, result.value, mark)
        result
    }

    override suspend fun transfer(familyId: String, transferId: String): TransferResult<Transfer> =
        online { remote.transfer(familyId, transferId) }

    override suspend fun latestTransfer(
        familyId: String,
        counterpartFamilyId: String,
        direction: TransferDirection,
    ): TransferResult<Transfer?> = online { remote.latest(familyId, counterpartFamilyId, direction) }

    override suspend fun editTransfer(
        familyId: String,
        transferId: String,
        changes: TransferChanges,
    ): TransferResult<Unit> {
        if (changes.isEmpty) return TransferResult.Success(Unit)
        return online {
            val mark = movements.changeMark()
            when (val result = remote.update(familyId, transferId, changes)) {
                is TransferResult.Failure -> result
                is TransferResult.Success -> {
                    apply(familyId, result.value.own.transfer?.counterpartFamilyId, result.value, mark)
                    TransferResult.Success(Unit)
                }
            }
        }
    }

    override suspend fun deleteTransfer(familyId: String, transferId: String): TransferResult<Unit> = online {
        val mark = movements.changeMark()
        val result = remote.delete(familyId, transferId)
        if (result is TransferResult.Success) movements.removeTransfer(transferId, mark)
        result
    }

    /** Lleva cada parte a su familia, tal como la devolvió el backend. */
    private suspend fun apply(familyId: String, counterpartId: String?, transfer: Transfer, mark: ChangeMark) {
        val parts = buildMap {
            put(familyId, transfer.own)
            counterpartId?.let { put(it, transfer.counterpart) }
        }
        movements.applyExternal(parts, mark)
    }

    /** Sin conexión no se llama al backend (CA-18). */
    private suspend inline fun <T> online(block: () -> TransferResult<T>): TransferResult<T> {
        if (!connectivity.isOnline.first()) {
            return TransferResult.Failure(TransferFailure.Movement(MovementFailure.Offline))
        }
        return block()
    }
}
