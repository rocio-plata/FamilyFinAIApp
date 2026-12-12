package com.rocioplata.familyfinaiapp.domain.assistant

import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Respuesta del Asistente (RF-06, RF-07): el texto, las cifras que cita (calculadas en el backend; la app solo les da
 * formato) y la cuota tras la respuesta. `toString` no incluye el texto: es contenido financiero de la familia.
 */
data class AssistantAnswer(
    val answer: String,
    val facts: List<AssistantFact>,
    val usage: AiUsage,
) {
    override fun toString(): String = "AssistantAnswer(facts=${facts.size}, usage=$usage)"
}

/**
 * Una cifra citada en la respuesta. [limit] solo viene en los presupuestos ([amount] es lo gastado); [percentage]
 * (un decimal, con signo en las variaciones) en desgloses, presupuestos y comparaciones. Los ids se leen, pero esta
 * versión no los usa: las cifras no navegan.
 */
data class AssistantFact(
    val label: String,
    val amount: Money,
    val limit: Money?,
    val percentage: BigDecimal?,
    val from: LocalDate,
    val to: LocalDate,
    val type: MovementType?,
    val categoryId: String?,
    val tagId: String?,
    val paymentMethodId: String?,
    val memberId: String?,
) {
    override fun toString(): String = "AssistantFact(from=$from, to=$to)"
}

enum class AssistantRole { USER, ASSISTANT }

/** Un turno anterior de la conversación que se envía como contexto (RF-08). */
data class AssistantTurn(val role: AssistantRole, val content: String) {
    override fun toString(): String = "AssistantTurn(role=$role, length=${content.length})"
}
