package com.rocioplata.familyfinaiapp.domain.assistant

import java.time.LocalDate

/**
 * Preguntas al Asistente (018). No guarda nada, ni en disco ni en memoria: la conversación vive en la pantalla. Comparte
 * la cuota con las sugerencias. Sin conexión devuelve [AssistantFailure.Offline] sin llamar.
 */
interface AssistantRepository {
    /**
     * Pregunta [question] (ya recortada, de 1 a 500) con la fecha local [today] y los turnos anteriores [history], del
     * más antiguo al más reciente. Con la respuesta se actualiza la cuota compartida; un 429 la deja agotada.
     */
    suspend fun ask(
        familyId: String,
        question: String,
        today: LocalDate,
        history: List<AssistantTurn>,
    ): AssistantResult<AssistantAnswer>
}
