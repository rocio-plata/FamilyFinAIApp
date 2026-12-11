package com.rocioplata.familyfinaiapp.ui.ai

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestion
import com.rocioplata.familyfinaiapp.domain.ai.SuggestionInput
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionFailure
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionResult
import com.rocioplata.familyfinaiapp.domain.ai.AiSuggestionsRepository
import com.rocioplata.familyfinaiapp.domain.ai.AiUsage
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptCaptureFiles
import com.rocioplata.familyfinaiapp.domain.ai.ReceiptImage
import com.rocioplata.familyfinaiapp.domain.money.Money
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.NewMovement
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Recrear la actividad con lo escrito y con una revisión abierta, con el ViewModel real (T-12 de la 015, CA-16), y con el
 * diálogo de voz abierto (T-06 de la 016, CA-09).
 */
@RunWith(AndroidJUnit4::class)
class AiTextLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private class FakeAi : AiSuggestionsRepository {
        val suggestion = AiSuggestion(
            id = "s-1", type = MovementType.EXPENSE, amount = Money(12_500, "CLP"), categoryId = null, tagId = null,
            date = LocalDate.now(), title = "Almuerzo", confidence = 0.9, expiresAt = Instant.now().plusSeconds(3600),
            input = SuggestionInput.Text("almuerzo 12500"),
        )
        val usageFlow = MutableStateFlow<AiUsage?>(AiUsage(30, 1, 29, Instant.now().plusSeconds(3600)))
        var suggestions = 0
        override val usage = usageFlow
        override fun pending(familyId: String) = MutableStateFlow<List<AiSuggestion>?>(null)
        override suspend fun refreshUsage(familyId: String) = AiSuggestionResult.Success(usageFlow.value!!)
        override suspend fun refreshPending(familyId: String) = AiSuggestionResult.Success(Unit)
        override suspend fun suggest(familyId: String, text: String): AiSuggestionResult<AiSuggestion> {
            suggestions++
            return AiSuggestionResult.Success(suggestion)
        }
        override suspend fun suggestFromReceipt(familyId: String, image: ReceiptImage): AiSuggestionResult<AiSuggestion> =
            error("No se usa")
        override suspend fun confirm(familyId: String, suggestionId: String, movement: NewMovement):
            AiSuggestionResult<Movement> = AiSuggestionResult.Failure(AiSuggestionFailure.Unknown)
        override suspend fun discard(familyId: String, suggestionId: String) = AiSuggestionResult.Success(Unit)
        override suspend fun clear() = Unit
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

    private val repository = FakeAi()
    private lateinit var viewModel: AiTextViewModel

    private fun show() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            viewModel = AiTextViewModel(
                repository, "f-1", "CLP", MovementDates(), NoConnectivity, onExit = {},
                receiptPreparer = { error("No se usa") }, receiptFiles = NoReceiptFiles,
            )
        }
        setContent()
    }

    // El ViewModel vive fuera de la composición, como en la app: sobrevive a recrear la actividad.
    private fun setContent() = rule.setContent {
        CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
            FamilyFinAIAppTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                AiTextContent(
                    state = state,
                    actions = AiTextActions(
                        onTextChange = viewModel::onTextChange,
                        onSuggest = viewModel::suggest,
                        onDictate = rememberDictateAction(onResult = viewModel::onDictationResult, onUnavailable = {}),
                    ),
                    review = { Text("Revisión de ${it.suggestion.id} n.º ${it.opening}") },
                    dictationAvailable = true,
                )
            }
        }
    }

    private fun dispatchDictation(requestCode: Int, text: String) =
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            registry.dispatchResult(
                requestCode,
                Activity.RESULT_OK,
                Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, arrayListOf(text)),
            )
        }

    @Test
    fun loDictadoSeAnadeAlCampo() {
        show()
        tag("ai_text_field").performTextInput("almuerzo")
        Espresso.closeSoftKeyboard()
        tag("ai_text_dictate").performClick()
        assertEquals(1, registry.launched.size)

        dispatchDictation(registry.launched.single(), "12500 con tarjeta")
        tag("ai_text_field").assertTextContains("almuerzo 12500 con tarjeta")
        tag("ai_text_counter").assertTextContains("26/500")
        assertEquals(0, repository.suggestions)
    }

    @Test
    fun conElDialogoAbierto_recrearYTerminarDeDictar_anadeElTexto() {
        show()
        tag("ai_text_field").performTextInput("almuerzo")
        Espresso.closeSoftKeyboard()
        tag("ai_text_dictate").performClick()
        val requestCode = registry.launched.single()

        rule.activityRule.scenario.recreate()
        setContent()
        dispatchDictation(requestCode, "12500")
        tag("ai_text_field").assertTextContains("almuerzo 12500")
        assertEquals("almuerzo 12500", viewModel.uiState.value.text)
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    @Test
    fun recrearConservaLoEscritoYLaRevision() {
        show()
        tag("ai_text_field").performTextInput("almuerzo 12500")
        Espresso.closeSoftKeyboard()

        rule.activityRule.scenario.recreate()
        setContent()
        tag("ai_text_field").assertTextContains("almuerzo 12500")
        tag("ai_text_counter").assertTextContains("14/500")

        tag("ai_text_suggest").performClick()
        rule.onNodeWithText("Revisión de s-1 n.º 1").assertIsDisplayed()

        rule.activityRule.scenario.recreate()
        setContent()
        rule.onNodeWithText("Revisión de s-1 n.º 1").assertIsDisplayed()
        assertEquals(1, repository.suggestions)
        assertEquals("almuerzo 12500", viewModel.uiState.value.text)
    }
}

private object NoReceiptFiles : ReceiptCaptureFiles {
    override fun newCaptureUri(): String = error("No se usa")
    override fun delete(uri: String) = Unit
}
