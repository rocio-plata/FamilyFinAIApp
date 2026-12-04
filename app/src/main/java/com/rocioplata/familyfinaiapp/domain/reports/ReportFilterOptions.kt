package com.rocioplata.familyfinaiapp.domain.reports

import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus

/** Un valor que se puede elegir en un filtro (RF-04). [id] y [name] nulos son «Sin etiqueta» o «Sin medio de pago». */
data class FilterOption(
    val id: String?,
    val name: String?,
    /** Solo en una etiqueta: la categoría a la que pertenece. */
    val categoryName: String? = null,
    val isArchived: Boolean = false,
    val isSelected: Boolean = false,
)

data class ReportFilterOptions(
    val categories: List<FilterOption> = emptyList(),
    val tags: List<FilterOption> = emptyList(),
    val paymentMethods: List<FilterOption> = emptyList(),
) {
    val selectedCount: Int get() = listOf(categories, tags, paymentMethods).sumOf { list -> list.count { it.isSelected } }
}

/**
 * Los valores que ofrece cada filtro: lo activo, lo archivado que tenga montos en [movements] (los meses que se están
 * mostrando) y lo ya elegido, para poder quitarlo. Las categorías son las del tipo y, con alguna elegida, las
 * etiquetas son solo las de ellas. Conserva el orden de los catálogos, con lo archivado al final.
 */
fun reportFilterOptions(
    type: MovementType,
    filters: ReportFilters,
    catalog: ReportCatalog,
    movements: List<Movement>,
): ReportFilterOptions {
    val used = movements.filter { it.type == type }
    val usedCategories = used.mapTo(mutableSetOf()) { it.categoryId }
    val usedTags = used.mapNotNullTo(mutableSetOf()) { it.tagId }
    val usedMethods = used.mapNotNullTo(mutableSetOf()) { it.paymentMethodId }
    val categoryType = if (type == MovementType.EXPENSE) CategoryType.EXPENSE else CategoryType.INCOME
    val ofType = catalog.categories.filter { it.type == categoryType }

    val categories = ofType.mapNotNull { category ->
        val archived = category.status == CategoryStatus.DEPRECATED
        val selected = category.id in filters.categoryIds
        FilterOption(category.id, category.name, isArchived = archived, isSelected = selected)
            .takeIf { !archived || selected || category.id in usedCategories }
    }
    val tags = ofType
        .filter { filters.categoryIds.isEmpty() || it.id in filters.categoryIds }
        .flatMap { category ->
            category.tags.sortedBy { it.displayOrder }.mapNotNull { tag ->
                val archived = tag.status == TagStatus.DEPRECATED || category.status == CategoryStatus.DEPRECATED
                val selected = tag.id in filters.tagIds
                FilterOption(tag.id, tag.name, category.name, archived, selected)
                    .takeIf { !archived || selected || tag.id in usedTags }
            }
        }
    val methods = catalog.paymentMethods.mapNotNull { method ->
        val archived = method.status == PaymentMethodStatus.DEPRECATED
        val selected = method.id in filters.paymentMethodIds
        FilterOption(method.id, method.name, isArchived = archived, isSelected = selected)
            .takeIf { !archived || selected || method.id in usedMethods }
    }
    return ReportFilterOptions(
        categories = categories.sortedBy { it.isArchived },
        tags = tags.sortedBy { it.isArchived } + FilterOption(null, null, isSelected = null in filters.tagIds),
        paymentMethods = methods.sortedBy { it.isArchived } +
            FilterOption(null, null, isSelected = null in filters.paymentMethodIds),
    )
}

/** Quita de los filtros lo que ya no existe en los catálogos. */
fun ReportFilters.existingIn(catalog: ReportCatalog): ReportFilters {
    val categoryIdsKnown = catalog.categories.mapTo(mutableSetOf()) { it.id }
    val tagIdsKnown = catalog.categories.flatMap { it.tags }.mapTo(mutableSetOf()) { it.id }
    val methodIdsKnown = catalog.paymentMethods.mapTo(mutableSetOf()) { it.id }
    return ReportFilters(
        categoryIds = categoryIds.filterTo(mutableSetOf()) { it in categoryIdsKnown },
        tagIds = tagIds.filterTo(mutableSetOf()) { it == null || it in tagIdsKnown },
        paymentMethodIds = paymentMethodIds.filterTo(mutableSetOf()) { it == null || it in methodIdsKnown },
    )
}
