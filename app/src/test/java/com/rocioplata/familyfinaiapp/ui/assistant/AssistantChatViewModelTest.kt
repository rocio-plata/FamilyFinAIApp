package com.rocioplata.familyfinaiapp.ui.assistant

import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantFailure
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantRole
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantTurn
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.ui.ai.AiUsageState
import com.rocioplata.familyfinaiapp.ui.ai.DictationResult
import com.rocioplata.familyfinaiapp.ui.movements.FakeConnectivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class AssistantChatViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val resetsAt = Instant.parse("2026-12-13T03:00:00Z")
    private val usage = AiUsage(30, 7, 23, resetsAt)
    private val today = LocalDate.of(2026, 12, 12)

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private class Rig(
        val vm: AssistantChatViewModel,
        val assistant: FakeAssistant,
        val ai: FakeAiUsage,
        val connectivity: FakeConnectivity,
        val insufficientRole: () -> Int,
    ) {
        val state get() = vm.uiState.value
    }

    private fun TestScope.create(initialUsage: AiUsage? = usage): Rig {
        val assistant = FakeAssistant().apply { result = { answered("Respuesta a ${it.question}") } }
        val ai = FakeAiUsage(initialUsage)
        val connectivity = FakeConnectivity()
        var insufficient = 0
        val vm = AssistantChatViewModel(
            assistant, ai, "f-1", MovementDates(Clock.fixed(Instant.parse("2026-12-12T15:00:00Z"), ZoneOffset.UTC)),
            connectivity, onInsufficientRole = { insufficient++ },
        )
        advanceUntilIdle()
        return Rig(vm, assistant, ai, connectivity) { insufficient }
    }

    private fun answered(text: String) = AssistantResult.Success(AssistantAnswer(text, emptyList(), usage))

    private fun Rig.ask(text: String) {
        vm.onInputChange(text)
        vm.send()
    }

    @Test
    fun alAbrir_vacioConLaCuota() = runTest {
        val rig = create()
        assertEquals(AssistantChatUiState(usage = AiUsageState.Known(usage)), rig.state)
        assertEquals(1, rig.ai.refreshes)
    }

    @Test
    fun enviar_muestraLaPreguntaYLaEsperaYDespuesLaRespuesta_conUnaSolaLlamada() = runTest {
        val rig = create()
        rig.assistant.gate = CompletableDeferred()

        rig.ask("  ¿Cuánto gastamos este mes?  ")
        rig.vm.send()
        rig.vm.send()
        advanceUntilIdle()

        assertEquals("¿Cuánto gastamos este mes?", rig.state.pending)
        assertEquals("", rig.state.input)
        assertFalse(rig.state.canSend)
        assertFalse(rig.state.canDictate)
        assertEquals(listOf("¿Cuánto gastamos este mes?"), rig.state.messages.map { (it as ChatMessage.User).text })
        // Mientras espera, el campo no cambia.
        rig.vm.onInputChange("otra")
        assertEquals("", rig.state.input)

        rig.assistant.gate?.complete(Unit)
        advanceUntilIdle()

        assertEquals(1, rig.assistant.asked.size)
        val asked = rig.assistant.asked.single()
        assertEquals("f-1", asked.familyId)
        assertEquals(today, asked.today)
        assertEquals(emptyList<AssistantTurn>(), asked.history)
        assertNull(rig.state.pending)
        val reply = rig.state.messages.last() as ChatMessage.Assistant
        assertEquals("Respuesta a ¿Cuánto gastamos este mes?", reply.answer.answer)
        assertTrue(reply.answer.facts.isEmpty())
    }

    @Test
    fun vacioO501Caracteres_noEnvian() = runTest {
        val rig = create()
        rig.ask("   ")
        rig.ask("a".repeat(501))
        advanceUntilIdle()

        assertTrue(rig.state.isTooLong)
        assertEquals(emptyList<AskedQuestion>(), rig.assistant.asked)
        rig.ask("a".repeat(500))
        advanceUntilIdle()
        assertEquals(1, rig.assistant.asked.size)
    }

    @Test
    fun laSegundaPregunta_llevaElParAnteriorComoContexto() = runTest {
        val rig = create()
        rig.ask("¿Cuánto gastamos este mes?")
        advanceUntilIdle()
        rig.ask("¿y el mes pasado?")
        advanceUntilIdle()

        assertEquals(
            listOf(
                AssistantTurn(AssistantRole.USER, "¿Cuánto gastamos este mes?"),
                AssistantTurn(AssistantRole.ASSISTANT, "Respuesta a ¿Cuánto gastamos este mes?"),
            ),
            rig.assistant.asked.last().history,
        )
    }

    @Test
    fun cadaFallo_devuelveLaPreguntaAlCampo_yNoEntraEnElHistorial() = runTest {
        val failures = listOf(
            AssistantFailure.Offline,
            AssistantFailure.Network,
            AssistantFailure.ProviderUnavailable,
            AssistantFailure.UsageLimit(resetsAt),
            AssistantFailure.InvalidQuestion,
            AssistantFailure.InvalidData,
            AssistantFailure.Unauthorized,
            AssistantFailure.Unknown,
        )
        failures.forEach { failure ->
            val rig = create()
            rig.assistant.result = { AssistantResult.Failure(failure) }

            rig.ask("¿Cuánto gastamos?")
            advanceUntilIdle()

            assertEquals(failure.toString(), "¿Cuánto gastamos?", rig.state.input)
            assertEquals(emptyList<ChatMessage>(), rig.state.messages)
            assertNull(rig.state.pending)
            val notice = rig.state.notice as AssistantChatNotice.Failure
            assertEquals(failure, notice.failure)
            assertEquals(failure == AssistantFailure.Network || failure == AssistantFailure.ProviderUnavailable, notice.canRetry)
        }
    }

    @Test
    fun trasUnFallo_reintentarEnviaDeNuevo_yLaSiguienteNoLlevaLaFallida() = runTest {
        val rig = create()
        rig.ask("primera")
        advanceUntilIdle()
        rig.assistant.result = { AssistantResult.Failure(AssistantFailure.ProviderUnavailable) }
        rig.ask("segunda")
        advanceUntilIdle()

        rig.assistant.result = { answered("ok") }
        rig.vm.retry()
        advanceUntilIdle()

        assertEquals(listOf("primera", "segunda", "segunda"), rig.assistant.asked.map { it.question })
        assertEquals(2, rig.assistant.asked.last().history.size)
        assertEquals(4, rig.state.messages.size)
        assertNull(rig.state.notice)
    }

    @Test
    fun sinPermiso_avisaALaPantallaPrincipal() = runTest {
        val rig = create()
        rig.assistant.result = { AssistantResult.Failure(AssistantFailure.InsufficientRole) }
        rig.ask("¿Cuánto gastamos?")
        advanceUntilIdle()
        assertEquals(1, rig.insufficientRole())
    }

    @Test
    fun cuotaEnCero_noEnvia_yUnaCuotaAgotadaAlEnviarLaBloquea() = runTest {
        val rig = create(initialUsage = usage.copy(used = 30, remaining = 0))
        rig.ask("¿Cuánto gastamos?")
        advanceUntilIdle()
        assertFalse(rig.state.canSend)
        assertEquals(emptyList<AskedQuestion>(), rig.assistant.asked)

        val other = create()
        other.assistant.result = {
            other.ai.usageFlow.value = usage.copy(used = 30, remaining = 0)
            AssistantResult.Failure(AssistantFailure.UsageLimit(resetsAt))
        }
        other.ask("¿Cuánto gastamos?")
        advanceUntilIdle()
        assertEquals("¿Cuánto gastamos?", other.state.input)
        assertFalse(other.state.canSend)
    }

    @Test
    fun cuotaDesconocida_permiteEnviar() = runTest {
        val rig = create(initialUsage = null)
        assertEquals(AiUsageState.Unknown, rig.state.usage)
        rig.ask("hola")
        advanceUntilIdle()
        assertEquals(1, rig.assistant.asked.size)
    }

    @Test
    fun ejemplo_reemplazaElCampoSinEnviar() = runTest {
        val rig = create()
        rig.vm.onInputChange("algo escrito")
        rig.vm.onExample("¿Cómo van los presupuestos?")
        advanceUntilIdle()
        assertEquals("¿Cómo van los presupuestos?", rig.state.input)
        assertEquals(emptyList<AskedQuestion>(), rig.assistant.asked)
    }

    @Test
    fun dictado_seAñadeSinEnviar_yConUnaPreguntaEnCursoSeIgnora() = runTest {
        val rig = create()
        rig.vm.onInputChange("cuánto")
        rig.vm.onDictationResult(DictationResult.Recognized("gastamos hoy"))
        assertEquals("cuánto gastamos hoy", rig.state.input)
        assertEquals(AssistantChatNotice.DictationAdded, rig.state.notice)
        rig.vm.consumeNotice()
        rig.vm.onDictationResult(DictationResult.NotRecognized)
        assertEquals(AssistantChatNotice.DictationFailed, rig.state.notice)
        rig.vm.onDictationResult(DictationResult.Cancelled)
        assertEquals("cuánto gastamos hoy", rig.state.input)

        rig.assistant.gate = CompletableDeferred()
        rig.vm.send()
        rig.vm.onDictationResult(DictationResult.Recognized("más"))
        assertEquals("", rig.state.input)
        advanceUntilIdle()
        assertEquals(1, rig.assistant.asked.size)
        assertEquals(1, rig.ai.refreshes)
    }

    @Test
    fun onStartYRecuperarLaConexion_actualizanLaCuota() = runTest {
        val rig = create()
        rig.vm.onStart()
        rig.connectivity.flow.emit(false)
        rig.connectivity.flow.emit(true)
        advanceUntilIdle()
        assertEquals(3, rig.ai.refreshes)
    }
}
