package com.rocioplata.familyfinaiapp.ui.transfers

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.ui.movements.messageRes

/** Texto de un fallo al guardar una transferencia. El de una de las partes dice en qué familia es. */
@Composable
internal fun transferFailureText(failure: TransferFailure, ownName: String, counterpartName: String?): String = when (failure) {
    TransferFailure.AlreadyExists -> stringResource(R.string.transfers_error_already_exists)
    TransferFailure.CounterpartNotAccessible ->
        stringResource(R.string.transfers_error_counterpart_not_accessible, counterpartName.orEmpty())
    TransferFailure.NotManageable -> stringResource(R.string.transfers_error_not_manageable)
    TransferFailure.NotFound -> stringResource(R.string.transfers_error_not_found)
    is TransferFailure.Side -> stringResource(
        R.string.transfers_error_in_family,
        if (failure.side == TransferSide.OWN) ownName else counterpartName.orEmpty(),
        stringResource(failure.failure.messageRes()),
    )
    is TransferFailure.Movement -> stringResource(failure.failure.messageRes())
}
