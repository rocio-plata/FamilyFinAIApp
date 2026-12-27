package com.rocioplata.familyfinaiapp.data.transfers

import com.rocioplata.familyfinaiapp.data.movements.MovementDto
import com.rocioplata.familyfinaiapp.data.movements.financial
import com.rocioplata.familyfinaiapp.data.movements.movementFailureOf
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSideInput
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** Las dos partes de una transferencia; la usan su recurso y la confirmación de una sugerencia de IA. */
@Serializable
internal data class TransferDto(val id: String, val own: MovementDto, val counterpart: MovementDto) {
    override fun toString(): String = "TransferDto(id=$id)"
}

/** Nulo si alguna parte no es válida o no se identifica como parte de esta transferencia. */
internal fun TransferDto.toDomain(dates: MovementDates): Transfer? {
    val ownPart = own.toDomain(dates)?.takeIf { it.transfer?.id == id } ?: return null
    val counterpartPart = counterpart.toDomain(dates)?.takeIf { it.transfer?.id == id } ?: return null
    return Transfer(id, ownPart, counterpartPart)
}

internal fun JsonObjectBuilder.putSide(name: String, side: TransferSideInput) = putJsonObject(name) {
    put("categoryId", side.categoryId)
    put("tagId", side.tagId)
    put("paymentMethodId", side.paymentMethodId)
}

/** Los códigos propios van antes que el estado: un `403` puede ser de la otra familia y no de la activa. */
internal fun transferFailureOf(status: HttpStatusCode, code: String?, sideName: String?): TransferFailure {
    val side = TransferSide.entries.firstOrNull { it.name == sideName }
    return when {
        code in ALREADY_EXISTS_CODES -> TransferFailure.AlreadyExists
        code in COUNTERPART_NOT_ACCESSIBLE_CODES -> TransferFailure.CounterpartNotAccessible
        code in NOT_MANAGEABLE_CODES -> TransferFailure.NotManageable
        code in NOT_FOUND_CODES -> TransferFailure.NotFound
        side != null -> TransferFailure.Side(side, movementFailureOf(status, code))
        else -> TransferFailure.Movement(movementFailureOf(status, code))
    }
}

private val ALREADY_EXISTS_CODES = financial("TRANSFER_ALREADY_EXISTS")
private val COUNTERPART_NOT_ACCESSIBLE_CODES = financial("COUNTERPART_FAMILY_NOT_ACCESSIBLE")
private val NOT_MANAGEABLE_CODES = financial("TRANSFER_NOT_MANAGEABLE")
private val NOT_FOUND_CODES = financial("TRANSFER_NOT_FOUND")
