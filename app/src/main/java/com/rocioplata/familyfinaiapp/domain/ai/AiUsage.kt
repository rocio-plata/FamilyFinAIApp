package com.rocioplata.familyfinaiapp.domain.ai

import java.time.Instant

/** Cuota diaria de sugerencias de la persona (RF-03); [resetsAt] es cuándo vuelve a estar completa. */
data class AiUsage(
    val limit: Int,
    val used: Int,
    val remaining: Int,
    val resetsAt: Instant,
) {
    val isExhausted: Boolean get() = remaining <= 0
}
