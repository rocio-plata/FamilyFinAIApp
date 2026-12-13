package com.rocioplata.familyfinaiapp.ui.ai

import com.rocioplata.familyfinaiapp.domain.assistant.Highlight

/** Estado de «Lo destacado del mes» en la pestaña «IA» (RF-01 a RF-04 de la 018). */
sealed interface HighlightsUiState {
    /** Aún no hay movimientos del mes (ni copia local ni respuesta del backend). */
    data object Loading : HighlightsUiState

    /** Sin copia local y la descarga del mes falló (por ejemplo, el primer uso sin conexión). */
    data object Unavailable : HighlightsUiState

    /** Hallazgos ya ordenados y recortados; [isStale] si los movimientos son de la copia local con más de 24 h. */
    data class Content(val items: List<Highlight>, val isStale: Boolean) : HighlightsUiState

    /** El mes no tiene nada destacado (RF-04). */
    data class Empty(val isStale: Boolean) : HighlightsUiState
}
