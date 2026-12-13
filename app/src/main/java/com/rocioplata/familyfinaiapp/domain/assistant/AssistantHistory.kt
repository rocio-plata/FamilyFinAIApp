package com.rocioplata.familyfinaiapp.domain.assistant

/** Contexto que se envía con cada pregunta (RF-08), dentro de los límites del backend. */
object AssistantHistory {
    const val MAX_TURNS = 10
    const val MAX_CHARACTERS = 4_000

    /**
     * Los pares pregunta-respuesta más recientes de [turns] (en orden cronológico, alternando [AssistantRole.USER] y
     * [AssistantRole.ASSISTANT]) que quepan en [MAX_TURNS] turnos y [MAX_CHARACTERS] caracteres, contando el contenido
     * recortado como el backend. Se añaden enteros, del más reciente hacia atrás, y se devuelven en orden cronológico con
     * el contenido recortado. Un turno sin su pareja (una pregunta sin respuesta) no se envía.
     */
    fun recent(turns: List<AssistantTurn>): List<AssistantTurn> {
        val pairs = turns.zipWithNext()
            .filterIndexed { index, _ -> index % 2 == 0 }
            .filter { (question, answer) -> question.role == AssistantRole.USER && answer.role == AssistantRole.ASSISTANT }
        val chosen = ArrayDeque<AssistantTurn>()
        var characters = 0
        for ((question, answer) in pairs.asReversed()) {
            val q = question.copy(content = question.content.trim())
            val a = answer.copy(content = answer.content.trim())
            val size = q.content.length + a.content.length
            if (chosen.size + 2 > MAX_TURNS || characters + size > MAX_CHARACTERS) break
            chosen.addFirst(a)
            chosen.addFirst(q)
            characters += size
        }
        return chosen.toList()
    }
}
