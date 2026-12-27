package com.rocioplata.familyfinaiapp.ui.movements

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.members.FamilyMember
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.ui.categories.CategoryIcons
import com.rocioplata.familyfinaiapp.ui.theme.Expense
import com.rocioplata.familyfinaiapp.ui.theme.Income
import com.rocioplata.familyfinaiapp.ui.transfers.transferLinkText

/**
 * Filas de movimientos agrupadas por día, compartidas por «Movimientos» y la lista de un monto de «Reportes».
 * Conserva el orden recibido: el repositorio ya entrega por día descendente y `createdAt` descendente.
 * [currency] solo puede ser nula si no hay movimientos.
 */
internal fun dayGroupsOf(
    movements: List<Movement>,
    categories: Map<String, Category>,
    paymentMethods: Map<String, PaymentMethod>,
    members: List<FamilyMember>?,
    currentUserId: String?,
    currency: String?,
): List<DayGroup> =
    movements.groupBy { it.date }.map { (date, ofDay) ->
        DayGroup(
            date = date,
            subtotal = ofDay.fold(Money.zero(checkNotNull(currency))) { total, m ->
                if (m.type == MovementType.INCOME) total + m.amount else total - m.amount
            },
            rows = ofDay.map { movement ->
                val category = categories[movement.categoryId]
                MovementRow(
                    id = movement.id,
                    type = movement.type,
                    title = movement.title,
                    amount = movement.amount,
                    categoryName = category?.name,
                    categoryIcon = category?.icon,
                    tagName = movement.tagId?.let { id -> category?.tags?.firstOrNull { it.id == id }?.name },
                    paymentMethodName = movement.paymentMethodId?.let { paymentMethods[it]?.name },
                    recordedBy = resolveMemberLabel(movement.recordedBy, currentUserId, members),
                    transfer = movement.transfer,
                )
            },
        )
    }

/** Cabecera de cada día y sus filas dentro de una lista perezosa. */
internal fun LazyListScope.dayGroups(groups: List<DayGroup>, onMovementClick: (String) -> Unit) {
    groups.forEach { group ->
        item(key = "day-${group.date.toEpochDay()}") { DayHeader(group) }
        items(group.rows, key = { it.id }) { row ->
            MovementRowItem(row, onClick = { onMovementClick(row.id) })
            if (row != group.rows.last()) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun DayHeader(group: DayGroup) {
    val subtotal = group.subtotal.formattedSigned()
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp)
            .semantics(mergeDescendants = true) {}.testTag("movements_day_${group.date.toEpochDay()}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = formatDay(group.date),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = subtotal,
            style = MaterialTheme.typography.labelLarge,
            color = if (group.subtotal.amountMinor < 0) Expense else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MovementRowItem(row: MovementRow, onClick: () -> Unit) {
    val context = LocalContext.current
    val amountText = row.amount.formattedFor(row.type)
    val typeText = stringResource(row.type.labelRes())
    val categoryText = row.categoryName ?: stringResource(R.string.movements_category_unknown)
    val recordedByText = row.recordedBy.text(context::getString)
    val transferText = row.transfer?.let { transferLinkText(it) }
    val description = listOfNotNull(
        stringResource(R.string.movements_row_description, typeText, row.title, amountText),
        transferText,
        categoryText,
        row.tagName,
        recordedByText,
    ).joinToString(", ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = description }
            .padding(vertical = 12.dp)
            .testTag("movement_row_${row.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = CategoryIcons.find(row.categoryIcon) ?: CategoryIcons.generic
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon.icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
        }
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                text = row.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (transferText != null) {
                Text(
                    text = transferText,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("movement_row_transfer_${row.id}"),
                )
            }
            Text(
                text = listOfNotNull(categoryText, row.tagName?.let { "#$it" }).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (recordedByText != null) RecordedBy(row.recordedBy, context::getString)
        }
        Text(
            text = amountText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = if (row.type == MovementType.EXPENSE) Expense else Income,
            maxLines = 1,
        )
    }
}

private fun MovementType.labelRes(): Int = when (this) {
    MovementType.EXPENSE -> R.string.movements_type_expense
    MovementType.INCOME -> R.string.movements_type_income
}

/** Iniciales y nombre de quien lo registró; el propio usuario lleva además la marca "Tú" (RF-15). Nunca el correo. */
@Composable
private fun RecordedBy(label: MemberLabel, getString: (Int) -> String) {
    val name = if (label is MemberLabel.You) label.displayName else label.text(getString)
    Row(modifier = Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(20.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            val initials = label.initials
            if (initials != null) {
                Text(initials, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
            } else {
                Icon(Icons.Outlined.Person, null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
        if (name != null) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp, end = 6.dp).weight(1f, fill = false),
            )
        }
        if (label is MemberLabel.You) {
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text(
                    text = getString(R.string.movements_recorded_by_you),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}
