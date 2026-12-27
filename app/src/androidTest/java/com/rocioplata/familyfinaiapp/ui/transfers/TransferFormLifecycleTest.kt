package com.rocioplata.familyfinaiapp.ui.transfers

import java.time.Instant
import com.rocioplata.familyfinaiapp.ui.movements.SuggestionReview
import com.rocioplata.familyfinaiapp.ui.movements.ReviewReference
import com.rocioplata.familyfinaiapp.domain.transfers.Transfer
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.movements.Movement
import com.rocioplata.familyfinaiapp.domain.money.Money
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesData
import com.rocioplata.familyfinaiapp.domain.categories.CategoriesRepository
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryResult
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.movements.MovementDates
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.MovementsRepository
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodResult
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsData
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodsRepository
import com.rocioplata.familyfinaiapp.domain.transfers.NewTransfer
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferResult
import com.rocioplata.familyfinaiapp.domain.transfers.TransfersRepository
import com.rocioplata.familyfinaiapp.ui.movements.MovementDraft
import com.rocioplata.familyfinaiapp.ui.movements.TransferEntry
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.lang.reflect.Proxy

/** El formulario de transferencia con su ViewModel real al recrear la actividad y en segundo plano (CA-17 de la 021). */
@RunWith(AndroidJUnit4::class)
class TransferFormLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    /** Base para dobles que solo implementan lo que usa el formulario. */
    private inline fun <reified T> unused(): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        error("No se usa: ${method.name}")
    } as T

    private val categories = object : CategoriesRepository by unused() {
        override fun categories(familyId: String) = flowOf(
            CategoriesData(CategoryType.entries.map { Category("$familyId-$it", it, "Hogar", null, CategoryStatus.ACTIVE, emptyList()) }),
        )
        override suspend fun refresh(familyId: String): CategoryResult<Unit> = CategoryResult.Success(Unit)
    }
    private val methods = object : PaymentMethodsRepository by unused() {
        override fun paymentMethods(familyId: String) =
            flowOf(PaymentMethodsData(listOf(PaymentMethod("$familyId-m", "Transferencia", PaymentMethodStatus.ACTIVE))))
        override suspend fun refresh(familyId: String): PaymentMethodResult<Unit> = PaymentMethodResult.Success(Unit)
    }
    private val movements = object : MovementsRepository by unused() {
        override suspend fun lastUsedPaymentMethodId(familyId: String): String? = null
    }
    private val created = mutableListOf<NewTransfer>()
    private val gate = CompletableDeferred<Unit>()
    private val transfers = object : TransfersRepository by unused() {
        override suspend fun createTransfer(familyId: String, transfer: NewTransfer): TransferResult<Nothing> {
            created += transfer
            gate.await()
            return TransferResult.Failure(TransferFailure.Movement(MovementFailure.Network))
        }
        override suspend fun latestTransfer(
            familyId: String,
            counterpartFamilyId: String,
            direction: TransferDirection,
        ): TransferResult<Transfer?> = TransferResult.Success(latest)
    }
    private var latest: Transfer? = null
    private lateinit var viewModel: TransferFormViewModel

    // Tras recrear, `Espresso.closeSoftKeyboard()` busca la vista raíz de la actividad anterior.
    @After
    fun closeKeyboard() {
        rule.activityRule.scenario.onActivity {
            WindowCompat.getInsetsController(it.window, it.window.decorView).hide(WindowInsetsCompat.Type.ime())
        }
    }

    private fun show(prefill: TransferPrefill? = null) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val dates = MovementDates()
            viewModel = TransferFormViewModel(
                transfers, movements, categories, methods,
                family = Family("f-1", "Personal", FamilyRole.OWNER, "CLP"),
                otherFamilies = listOf(Family("f-2", "Casa", FamilyRole.OWNER, "CLP")),
                entry = TransferEntry("tr-1", 1, prefill?.start ?: MovementDraft.blank(dates.today()), prefill),
                dates = dates,
                onSaved = {}, onAlreadyRegistered = {}, onClose = {}, onTypeChange = { _, _ -> }, onFamiliesOutdated = {},
            )
        }
        setContent()
    }

    private fun setContent() = rule.setContent {
        FamilyFinAIAppTheme {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            TransferFormContent(state, viewModel.actions())
        }
    }

    private fun recreate() {
        rule.activityRule.scenario.recreate()
        setContent()
        rule.waitForIdle()
    }

    private fun tag(value: String) = rule.onNodeWithTag(value).performScrollTo()

    private fun fill() {
        tag("transfer_form_family_f-2").performClick()
        tag("movement_form_amount").performTextInput("50000")
        tag("movement_form_title").performTextInput("Arriendo")
        tag("transfer_own_category_f-1-EXPENSE").performClick()
        tag("transfer_counterpart_category_f-2-INCOME").performClick()
    }

    private fun assertFilled() {
        tag("transfer_form_family_f-2").assertIsSelected()
        tag("movement_form_amount").assertTextContains("50000")
        tag("movement_form_title").assertTextContains("Arriendo")
        tag("transfer_own_category_f-1-EXPENSE").assertIsSelected()
        tag("transfer_counterpart_category_f-2-INCOME").assertIsSelected()
        tag("transfer_counterpart_payment_f-2-m").assertIsSelected()
    }

    @Test
    fun recreatingKeepsTheCounterpartAndEverythingWritten_andLeavingAsksToDiscard() {
        show()
        fill()
        recreate()
        assertFilled()

        rule.onNodeWithTag("movement_form_close").performClick()
        rule.onNodeWithTag("movement_form_discard_dialog").assertIsDisplayed()
        recreate()
        rule.onNodeWithTag("movement_form_discard_dialog").assertIsDisplayed()
        rule.onNodeWithTag("movement_form_discard_keep").performClick()
        assertFilled()
    }

    @Test
    fun goingToTheBackgroundAndBackKeepsEverything() {
        show()
        fill()
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        assertFilled()
    }

    @Test
    fun recreatingWhileSavingDoesNotSaveTwice_andTheFailureKeepsWhatWasWritten() {
        show()
        fill()
        tag("movement_form_save").performClick()
        recreate()
        rule.onNodeWithTag("movement_form_saving", useUnmergedTree = true).assertExists()

        gate.complete(Unit)
        rule.waitForIdle()
        assertFilled()
        assertEquals(1, created.size)
        rule.onNodeWithTag("transfer_own_title").assertTextEquals("Sale de Personal")
    }

    @Test
    fun recreatingAReviewKeepsTheProposalTheFilledCategoryAndTheChanges() {
        val today = MovementDates().today()
        fun part(id: String, type: MovementType, category: String) = Movement(
            id, type, Money(50_000, "CLP"), category, null, null, "Arriendo", null, today.minusMonths(1), "u-1", Instant.EPOCH,
        )
        latest = Transfer("tr-0", part("a", MovementType.EXPENSE, "f-1-EXPENSE"), part("b", MovementType.INCOME, "f-2-INCOME"))
        show(
            TransferPrefill(
                start = MovementDraft(MovementType.EXPENSE, "50000", "Arriendo", "", today, "f-1-EXPENSE", null, null),
                counterpartFamilyId = "f-2",
                issue = null,
                review = SuggestionReview(ReviewReference.Text("pasé 50 mil a Casa"), lowConfidence = false, otherCurrency = false),
            ),
        )
        assertFilled()
        tag("movement_form_note").performTextInput("diciembre")
        tag("movement_form_note").assertTextContains("diciembre")

        recreate()

        assertFilled()
        tag("ai_review_raw_text").assertExists()
        tag("movement_form_note").assertTextContains("diciembre")
    }
}
