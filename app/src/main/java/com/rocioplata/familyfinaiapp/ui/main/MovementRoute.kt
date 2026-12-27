package com.rocioplata.familyfinaiapp.ui.main

import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.proposals.Proposal

/**
 * Pantallas de un movimiento (RF-04, RF-08 y RF-09), a pantalla completa y sin cabecera ni barra inferior.
 * Son [ManagementRoute]: viven en memoria en [MainViewModel], ligadas a la familia con la que se abrieron,
 * y al cerrarlas se vuelve a la pestaña desde la que se abrieron.
 */
sealed interface MovementRoute : ManagementRoute {
    /**
     * "Nuevo movimiento": el botón "+" de Inicio y de Movimientos lo abre vacío; una tarjeta de categoría del
     * dashboard lo abre con el [type] y la [categoryId] ya elegidos (RF-11 de la 008); «Registrar» en un recurrente que
     * falta de la pestaña «IA», con los datos de su último registro ([recurring], RF-08 de la 019), o en una transferencia que falta, ya en su formulario
     * ([frequentTransfer], RF-20 de la 021).
     */
    data class Create(
        val categoryId: String? = null,
        val type: MovementType? = null,
        val recurring: Proposal.MissingRecurring? = null,
        val frequentTransfer: Proposal.MissingTransfer? = null,
    ) : MovementRoute

    /** Detalle de un movimiento del listado. */
    data class Detail(val movementId: String) : MovementRoute

    /** Edición; solo se abre desde el detalle del mismo movimiento y atrás vuelve a él. */
    data class Edit(val movementId: String) : MovementRoute

    /**
     * Edición de la transferencia de la que [movementId] es una parte (RF-09 de la 021); como [Edit], solo desde su detalle.
     */
    data class EditTransfer(val movementId: String, val transferId: String) : MovementRoute

    /**
     * «Escribir con IA» (015): el «+» de la pestaña «IA» la abre con el campo vacío; tocar una pendiente de la lista, ya en
     * la revisión de [suggestionId]. La revisión es estado de la pantalla, no otra ruta.
     */
    data class AiText(val suggestionId: String? = null) : MovementRoute
}
