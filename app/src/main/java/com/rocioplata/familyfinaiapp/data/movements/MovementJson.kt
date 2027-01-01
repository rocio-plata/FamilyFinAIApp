package com.rocioplata.familyfinaiapp.data.movements

import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.movements.TransferLink
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * Un movimiento tal como lo devuelve el backend. Lo comparten el listado de movimientos y la confirmación de una
 * sugerencia de IA (015), cuya respuesta no trae `recordedBy`.
 */
@Serializable
internal data class MovementDto(
    val id: String,
    val recordedBy: String? = null,
    val type: String,
    val amount: MoneyDto,
    val categoryId: String,
    val tagId: String? = null,
    val paymentMethodId: String? = null,
    val title: String,
    val note: String? = null,
    val occurredOn: String,
    val createdAt: String,
    val transfer: TransferLinkDto? = null,
) {
    /** Nulo si algún dato no es válido o si falta quién lo registró y no se indica [recordedByIfMissing]. */
    fun toDomain(dates: MovementDates, recordedByIfMissing: String? = null): Movement? {
        val movementType = movementTypeOf(type) ?: return null
        if (amount.amount < 0 || !Money.isKnown(amount.currency)) return null
        val occurred = parseInstant(occurredOn) ?: return null
        val created = parseInstant(createdAt) ?: return null
        return Movement(
            id = id,
            type = movementType,
            amount = Money(amount.amount, amount.currency),
            categoryId = categoryId,
            tagId = tagId,
            paymentMethodId = paymentMethodId,
            title = title,
            note = note,
            date = dates.dayOf(occurred),
            recordedBy = recordedBy ?: recordedByIfMissing ?: return null,
            createdAt = created,
            transfer = transfer?.let { it.toDomain() ?: return null },
        )
    }
}

/** Presente si el movimiento es una de las partes de una transferencia (contrato §3.4.4). */
@Serializable
internal data class TransferLinkDto(
    val id: String,
    val direction: String,
    val counterpartFamilyName: String,
    val counterpartFamilyId: String? = null,
    val linked: Boolean,
    val canManage: Boolean,
    // Opcional: un backend o una copia anteriores a la 022 no lo traen.
    val counterpartFamilyDeleted: Boolean = false,
) {
    fun toDomain(): TransferLink? = transferDirectionOf(direction)?.let {
        TransferLink(id, it, counterpartFamilyName, counterpartFamilyId, linked, canManage, counterpartFamilyDeleted)
    }
}

@Serializable
internal data class MoneyDto(val amount: Long, val currency: String)

internal fun movementTypeOf(value: String): MovementType? = MovementType.entries.firstOrNull { it.name == value }

internal fun transferDirectionOf(value: String): TransferDirection? =
    TransferDirection.entries.firstOrNull { it.name == value }

private fun parseInstant(value: String): Instant? = try {
    Instant.parse(value)
} catch (_: DateTimeParseException) {
    null
}

/**
 * Fallo de un alta o cambio de movimiento según el estado y el código de error (solo `error`; `message` no se lee).
 * El código manda sobre el estado porque un `404` puede ser una categoría o un medio de pago que ya no existen y no
 * el movimiento.
 */
internal fun movementFailureOf(status: HttpStatusCode, code: String?): MovementFailure = when {
    status == HttpStatusCode.Forbidden -> MovementFailure.NotAllowed
    code in BELONGS_TO_TRANSFER_CODES -> MovementFailure.BelongsToTransfer
    code in FUTURE_DATE_CODES -> MovementFailure.FutureDate
    code in CATEGORY_UNAVAILABLE_CODES -> MovementFailure.CategoryUnavailable
    code in TAG_UNAVAILABLE_CODES -> MovementFailure.TagUnavailable
    code in PAYMENT_METHOD_UNAVAILABLE_CODES -> MovementFailure.PaymentMethodUnavailable
    code in TYPE_MISMATCH_CODES -> MovementFailure.TypeMismatch
    code == CURRENCY_MISMATCH_CODE -> MovementFailure.CurrencyMismatch
    code in NOT_FOUND_CODES || status == HttpStatusCode.NotFound -> MovementFailure.NotFound
    status == HttpStatusCode.Unauthorized -> MovementFailure.Unauthorized
    status == HttpStatusCode.BadRequest -> MovementFailure.InvalidData
    else -> MovementFailure.Unknown
}

// El contrato documenta `FINANCIAL.*`, pero el backend emite `FINANCIAL_TRACKING.*` (BG-07 de la 007). Se aceptan
// los dos prefijos para no depender de cuándo se alinee la documentación.
internal fun financial(vararg codes: String) = codes.flatMap { listOf("FINANCIAL_TRACKING.$it", "FINANCIAL.$it") }.toSet()

private val FUTURE_DATE_CODES = financial("FUTURE_TRANSACTION_DATE")
private val CATEGORY_UNAVAILABLE_CODES = financial("CATEGORY_NOT_ACTIVE", "CATEGORY_NOT_FOUND")
private val TAG_UNAVAILABLE_CODES = financial("TAG_NOT_ACTIVE", "TAG_DOES_NOT_BELONG_TO_CATEGORY")
private val PAYMENT_METHOD_UNAVAILABLE_CODES = financial(
    "PAYMENT_METHOD_NOT_ACTIVE",
    "PAYMENT_METHOD_NOT_FOUND",
    "NO_DEFAULT_PAYMENT_METHOD_SET",
)
private val TYPE_MISMATCH_CODES = financial("CANNOT_RECLASSIFY_ACROSS_TYPES", "TRANSFER_CATEGORY_TYPE_MISMATCH")
private val BELONGS_TO_TRANSFER_CODES = financial("ITEM_BELONGS_TO_TRANSFER")
private val NOT_FOUND_CODES = financial("FINANCIAL_ITEM_NOT_FOUND")
private const val CURRENCY_MISMATCH_CODE = "SHARED.CURRENCY_MISMATCH"
