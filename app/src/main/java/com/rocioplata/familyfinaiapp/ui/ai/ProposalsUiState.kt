package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.proposals.Proposal

/** Estado de la sección «Propuestas» de la pestaña «IA» (RF-01 a RF-04 de la 019). */
sealed interface ProposalsUiState {
    /** Aún faltan movimientos de alguno de los 4 meses que se necesitan. */
    data object Loading : ProposalsUiState

    /** Algún mes necesario no tiene copia local y su descarga falló (por ejemplo, el primer uso sin conexión). */
    data object Unavailable : ProposalsUiState

    /** Propuestas vigentes ya ordenadas; [isStale] si algún mes es de la copia local con más de 24 h. */
    data class Content(val items: List<Proposal>, val isStale: Boolean) : ProposalsUiState

    /** No hay propuestas vigentes (RF-04). */
    data class Empty(val isStale: Boolean) : ProposalsUiState
}
