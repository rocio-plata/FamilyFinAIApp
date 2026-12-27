package com.rocioplata.familyfinaiapp.ui.assistant

import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.core.app.ActivityOptionsCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.R
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.ai.UsageMark
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantAnswer
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantRepository
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantResult
import com.rocioplata.familyfinaiapp.domain.assistant.AssistantTurn
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.ui.ai.rememberDictateAction
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDate

/**
 * Chat del Asistente con el ViewModel real al recrear la actividad: «Dictar» con el diálogo abierto (T-11 de la 018,
 * CA-21) y la conversación, el campo, la posición de la lista y la pregunta en curso (T-12, CA-15, CA-16).
 */
@RunWith(AndroidJUnit4::class)
class AssistantChatLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val quota = AiUsage(30, 7, 23, Instant.now().plusSeconds(3_600))

    private inner class FakeAssistant : AssistantRepository {
        val asked = mutableListOf<String>()
        var gate: CompletableDeferred<Unit>? = null
        override suspend fun ask(
            familyId: String,
            question: String,
            today: LocalDate,
            history: List<AssistantTurn>,
        ): AssistantResult<AssistantAnswer> {
            asked += question
            gate?.await()
            return AssistantResult.Success(AssistantAnswer("Respuesta a $question", emptyList(), quota))
        }
    }

    private inner class FakeAiUsage : AiSuggestionsRepository {
        val usageFlow = MutableStateFlow<AiUsage?>(quota)
        override val usage: Flow<AiUsage?> = usageFlow
        override fun pending(familyId: String) = MutableStateFlow<List<AiSuggestion>?>(null)
        override suspend fun refreshUsage(familyId: String) = AiSuggestionResult.Success(usageFlow.value!!)
        override suspend fun refreshPending(familyId: String) = AiSuggestionResult.Success(Unit)
        override suspend fun suggest(familyId: String, text: String, supportsTransfers: Boolean): AiSuggestionResult<AiSuggestion> = error("No se usa")
        override suspend fun confirmTransfer(familyId: String, transfer: NewTransfer): AiSuggestionResult<Transfer> =
            error("No se usa")
        override suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> =
            error("No se usa")
        override suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement):
            AiSuggestionResult<Movement> = error("No se usa")
        override suspend fun discard(familyId: String, suggestionId: String): AiSuggestionResult<Unit> = error("No se usa")
        override suspend fun clear() = Unit
        override fun usageMark() = UsageMark(0)
        override fun updateUsage(usage: AiUsage, mark: UsageMark) = Unit
        override suspend fun markUsageExhausted(familyId: String, resetsAt: Instant?, mark: UsageMark) = Unit
    }

    private object NoConnectivity : ConnectivityObserver {
        override val isOnline = emptyFlow<Boolean>()
    }

    /** Como el registro de la actividad: recuerda lo lanzado y entrega el resultado cuando se le pide. */
    private class TestRegistry : ActivityResultRegistry() {
        val launched = mutableListOf<Int>()
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            launched += requestCode
        }
    }

    private val registry = TestRegistry()
    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
    }
    private val assistant = FakeAssistant()
    private val ai = FakeAiUsage()
    private lateinit var viewModel: AssistantChatViewModel

    // Tras recrear la actividad, `Espresso.closeSoftKeyboard()` busca la vista raíz de la anterior: se cierra con la ventana
    // actual, para que el siguiente test no encuentre el teclado abierto.
    @After
    fun closeKeyboard() {
        rule.activityRule.scenario.onActivity {
            WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime())
        }
    }

    private fun show(dictationAvailable: Boolean = true) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            viewModel = AssistantChatViewModel(assistant, ai, "f-1", MovementDates(), NoConnectivity)
        }
        setContent(dictationAvailable)
    }

    // El ViewModel vive fuera de la composición, como en la app: sobrevive a recrear la actividad.
    private fun setContent(dictationAvailable: Boolean = true) = rule.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
            FamilyFinAIAppTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                // Igual que en `AssistantChatScreen`.
                AssistantChatContent(
                    state = state,
                    actions = AssistantChatActions(
                        onInputChange = viewModel::onInputChange,
                        onSend = viewModel::send,
                        onExample = viewModel::onExample,
                        onNoticeConsumed = viewModel::consumeNotice,
                        onDictate = rememberDictateAction(
                            onResult = viewModel::onDictationResult,
                            onUnavailable = {},
                            prompt = R.string.assistant_dictation_prompt,
                        ),
                    ),
                    dictationAvailable = dictationAvailable,
                )
            }
        }
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    private fun dispatchDictation(requestCode: Int, text: String) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            registry.dispatchResult(
                requestCode,
                Activity.RESULT_OK,
                Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(text)),
            )
        }

    @Test
    fun loDictadoSeAnadeAlCampoSinEnviar() {
        show()
        tag("assistant_field").performTextInput("cuánto")
        Espresso.closeSoftKeyboard()
        tag("assistant_dictate").performClick()
        assertEquals(1, registry.launched.size)

        dispatchDictation(registry.launched.single(), "gastamos este mes")
        tag("assistant_field").assertTextContains("cuánto gastamos este mes")
        assertEquals(emptyList<String>(), assistant.asked)
    }

    @Test
    fun conElDialogoAbierto_recrearYTerminarDeDictar_anadeElTexto() {
        show()
        tag("assistant_dictate").performClick()
        val requestCode = registry.launched.single()

        rule.activityRule.scenario.recreate()
        setContent()
        dispatchDictation(requestCode, "¿cómo van los presupuestos?")
        tag("assistant_field").assertTextContains("¿cómo van los presupuestos?")
        assertEquals(emptyList<String>(), assistant.asked)
    }

    @Test
    fun sinReconocimientoDeVoz_noHayBoton() {
        show(dictationAvailable = false)
        tag("assistant_dictate").assertDoesNotExist()
    }

    @Test
    fun recrearConservaLaConversacionElCampoYLaPosicion() {
        show()
        repeat(6) { i ->
            // Preguntas largas para que la conversación no quepa en la pantalla.
            tag("assistant_field").performTextInput("pregunta $i " + "sobre los gastos de la familia ".repeat(5))
            tag("assistant_send").performClick()
            rule.waitUntil(5_000) { viewModel.uiState.value.messages.size == (i + 1) * 2 }
        }
        tag("assistant_field").performTextInput("a medio escribir")
        Espresso.closeSoftKeyboard()
        // La persona sube al principio de la conversación.
        // La conversación ya no cabe: el primer mensaje quedó arriba, fuera de la pantalla; la persona sube a él.
        tag("assistant_message_0").assertIsNotDisplayed()
        tag("assistant_messages").performScrollToIndex(0)
        tag("assistant_message_0").assertIsDisplayed()

        rule.activityRule.scenario.recreate()
        setContent()

        assertEquals(12, viewModel.uiState.value.messages.size)
        tag("assistant_field").assertTextContains("a medio escribir")
        // La lista no salta al final al recrearse.
        tag("assistant_message_0").assertIsDisplayed()
        assertEquals(6, assistant.asked.size)
    }

    @Test
    fun alLlegarLaRespuesta_laListaLaMuestra() {
        show()
        repeat(4) { i ->
            tag("assistant_field").performTextInput("pregunta $i " + "sobre los gastos de la familia ".repeat(5))
            tag("assistant_send").performClick()
            rule.waitUntil(5_000) { viewModel.uiState.value.messages.size == (i + 1) * 2 }
        }
        // La respuesta sustituye al indicador «Pensando…»: el número de elementos no cambia, pero la lista debe seguirla.
        assistant.gate = CompletableDeferred()
        tag("assistant_field").performTextInput("última")
        tag("assistant_send").performClick()
        tag("assistant_thinking").assertIsDisplayed()
        assistant.gate?.complete(Unit)
        rule.waitUntil(5_000) { viewModel.uiState.value.pending == null }
        rule.waitForIdle()
        val answerId = viewModel.uiState.value.messages.last().id
        tag("assistant_message_$answerId").assertIsDisplayed()
    }

    @Test
    fun conUnaPreguntaEnCurso_recrear_laRespuestaLlegaUnaSolaVez() {
        show()
        assistant.gate = CompletableDeferred()
        tag("assistant_field").performTextInput("¿Cuánto gastamos?")
        tag("assistant_send").performClick()
        Espresso.closeSoftKeyboard()
        tag("assistant_thinking").assertIsDisplayed()

        rule.activityRule.scenario.recreate()
        setContent()
        tag("assistant_thinking").assertIsDisplayed()

        assistant.gate?.complete(Unit)
        rule.waitUntil(5_000) { viewModel.uiState.value.pending == null }
        rule.waitForIdle()

        val answers = viewModel.uiState.value.messages.filterIsInstance<ChatMessage.Assistant>()
        assertEquals(listOf("Respuesta a ¿Cuánto gastamos?"), answers.map { it.answer.answer })
        assertEquals(listOf("¿Cuánto gastamos?"), assistant.asked)
        assertNull(viewModel.uiState.value.pending)
        rule.onNodeWithTag("assistant_messages").assertIsDisplayed()
        tag("assistant_thinking").assertDoesNotExist()
    }
}
