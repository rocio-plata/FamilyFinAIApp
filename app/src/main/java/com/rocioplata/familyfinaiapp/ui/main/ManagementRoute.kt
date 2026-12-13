package com.rocioplata.familyfinaiapp.ui.main

import com.rocioplata.familyfinaiapp.domain.proposals.Proposal

/**
 * Pantalla de gestión abierta sobre las pestañas, a pantalla completa y sin cabecera ni barra inferior
 * (RF-01 de 005 y de 006). Es una sola ruta en memoria en [MainViewModel], por lo que dos gestiones
 * nunca están abiertas a la vez; sin ruta (`null`) se muestran las pestañas.
 */
sealed interface ManagementRoute

/** Listado de medios de pago de la familia activa; el alta y el renombrado son un diálogo sobre él. */
data object PaymentMethodsRoute : ManagementRoute

/** «Perfil» del usuario (RF-01 de la 011): no depende de ninguna familia y se abre también sin ellas. */
data object ProfileRoute : ManagementRoute

/**
 * Chat del Asistente (RF-05 de la 018), ligado a la familia activa con la que se abrió. La conversación vive en su
 * ViewModel, cuya clave lleva la apertura de la ruta: atrás vuelve a la pestaña «IA» y la conversación se pierde (RF-10).
 */
data object AssistantRoute : ManagementRoute

/**
 * Revisiones de la bandeja de propuestas de la pestaña «IA» (019), ligadas a la familia activa con la que se abrieron.
 * Empiezan con lo que proponía la tarjeta al abrirse; atrás vuelve a la pestaña.
 */
sealed interface ProposalRoute : ManagementRoute {
    /** «Revisar y crear» de una propuesta de presupuestos (RF-10). */
    data class Budgets(val plan: Proposal.BudgetPlan) : ProposalRoute

    /** «Mover» de una propuesta de ordenar categorías (RF-13). */
    data class Recategorize(val proposal: Proposal.Recategorize) : ProposalRoute
}
