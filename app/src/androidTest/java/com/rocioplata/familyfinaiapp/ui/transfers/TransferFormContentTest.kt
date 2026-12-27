package com.rocioplata.familyfinaiapp.ui.transfers

import com.rocioplata.familyfinaiapp.ui.movements.SuggestionReview
import com.rocioplata.familyfinaiapp.ui.movements.ReviewReference
import com.rocioplata.familyfinaiapp.domain.ai.TransferIssue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.categories.Category
import com.rocioplata.familyfinaiapp.domain.categories.CategoryStatus
import com.rocioplata.familyfinaiapp.domain.categories.CategoryType
import com.rocioplata.familyfinaiapp.domain.categories.Tag
import com.rocioplata.familyfinaiapp.domain.categories.TagStatus
import com.rocioplata.familyfinaiapp.domain.movements.AmountError
import com.rocioplata.familyfinaiapp.domain.movements.MovementFailure
import com.rocioplata.familyfinaiapp.domain.movements.MovementType
import com.rocioplata.familyfinaiapp.domain.movements.TransferDirection
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethod
import com.rocioplata.familyfinaiapp.domain.paymentmethods.PaymentMethodStatus
import com.rocioplata.familyfinaiapp.domain.transfers.TransferFailure
import com.rocioplata.familyfinaiapp.domain.transfers.TransferSide
import com.rocioplata.familyfinaiapp.ui.movements.FormOptionsState
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class TransferFormContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val casa = CounterpartOption("f-2", "Casa", "CLP", isEligible = true)
    private val viaje = CounterpartOption("f-3", "Viaje", "USD", isEligible = false)

    private fun side(name: String, type: CategoryType) = TransferSideUiState(
        familyName = name,
        categories = listOf(Category("c-1", type, "Hogar", "home", CategoryStatus.ACTIVE, emptyList())),
        categoryId = "c-1",
        tags = listOf(Tag("t-1", "arriendo", TagStatus.ACTIVE, 0)),
        tagId = null,
        paymentMethods = listOf(PaymentMethod("m-1", "Transferencia", PaymentMethodStatus.ACTIVE)),
        paymentMethodId = "m-1",
        options = FormOptionsState.Ready,
        noCategories = false,
        noPaymentMethods = false,
    )

    private val own = side("Personal", CategoryType.EXPENSE)
    private val other = side("Casa", CategoryType.INCOME)

    private val filled = TransferFormUiState(
        direction = TransferDirection.OUT,
        families = listOf(casa, viaje),
        counterpartId = "f-2",
        amountText = "50000",
        amountPreview = null,
        currency = "CLP",
        title = "Arriendo",
        note = "",
        date = LocalDate.of(2026, 11, 16),
        today = LocalDate.of(2026, 11, 16),
        own = own,
        counterpart = other,
        errors = TransferFormErrors(),
        isSaving = false,
        confirmingDiscard = false,
        notice = null,
    )

    private fun show(state: TransferFormUiState, actions: TransferFormActions = TransferFormActions(), fontScale: Float = 1f) =
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                FamilyFinAIAppTheme { TransferFormContent(state, actions) }
            }
        }

    private fun tag(value: String): SemanticsNodeInteraction = rule.onNodeWithTag(value).performScrollTo()
    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    @Test
    fun showsOriginAndDestinationWithABlockForEachFamily() {
        show(filled)

        tag("movement_form_type_TRANSFER").assertIsSelected()
        rule.onNodeWithTag("transfer_form_from").assertTextEquals("Sale de", "Personal")
        rule.onNodeWithTag("transfer_form_to").assertTextEquals("Entra en", "Casa")
        tag("transfer_own_title").assertTextEquals("Sale de Personal").assert(isHeading)
        tag("transfer_counterpart_title").assertTextEquals("Entra en Casa").assert(isHeading)
        assertTrue(
            rule.onNodeWithTag("transfer_own").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("transfer_counterpart").getUnclippedBoundsInRoot().top,
        )
    }

    @Test
    fun invertedTheOriginBlockIsStillFirst() {
        show(filled.copy(direction = TransferDirection.IN))

        rule.onNodeWithTag("transfer_form_from").assertTextEquals("Sale de", "Casa")
        tag("transfer_counterpart_title").assertTextEquals("Sale de Casa")
        tag("transfer_own_title").assertTextEquals("Entra en Personal")
        assertTrue(
            rule.onNodeWithTag("transfer_counterpart").getUnclippedBoundsInRoot().top <
                rule.onNodeWithTag("transfer_own").getUnclippedBoundsInRoot().top,
        )
    }

    @Test
    fun aFamilyWithAnotherCurrencyIsDisabledAndReadWithItsReason() {
        show(filled)

        tag("transfer_form_family_f-2").assertIsSelected().assertIsEnabled().assertHeightIsAtLeast(48.dp)
        tag("transfer_form_family_f-3").assertIsNotEnabled().assertTextContains("Viaje")
            .assertTextContains("Usa otra moneda (USD)", substring = true)
    }

    @Test
    fun withoutACounterpartOnlyTheOwnBlockIsShown() {
        show(filled.copy(counterpartId = null, counterpart = null, errors = TransferFormErrors(counterpart = true)))

        rule.onNodeWithTag("transfer_form_to").assertTextEquals("Entra en", "Sin elegir")
        rule.onAllNodesWithTag("transfer_counterpart").assertCountEquals(0)
        rule.onAllNodesWithTag("transfer_form_privacy").assertCountEquals(0)
        tag("transfer_form_counterpart_error").assertTextEquals("Elige la otra familia.")
    }

    @Test
    fun withACounterpartItWarnsWhatEachFamilyWillSee() {
        show(filled)
        tag("transfer_form_privacy").assertTextEquals(
            "Los miembros de Personal verán el nombre de Casa, y al revés. El concepto y las observaciones se ven en las dos familias.",
        )
    }

    @Test
    fun theWarningsOfEachBlockNameItsFamily() {
        show(
            filled.copy(
                errors = TransferFormErrors(amount = AmountError.REQUIRED),
                own = own.copy(categoryId = null, categoryError = true),
                counterpart = other.copy(
                    paymentMethodId = null, paymentMethodError = true, failure = MovementFailure.PaymentMethodUnavailable,
                ),
            ),
        )

        rule.onNodeWithText("Escribe el monto.").assertExists()
        tag("transfer_own_category_error").assertTextEquals("Elige una categoría en Personal.")
        tag("transfer_counterpart_payment_error").assertTextEquals("Elige un medio de pago en Casa.")
        tag("transfer_counterpart_failure").assertTextContains("ya no está disponible", substring = true)
        rule.onAllNodesWithTag("transfer_own_failure").assertCountEquals(0)
    }

    @Test
    fun loadingErrorAndMissingOptionsAreOfTheirBlock() {
        val retried = mutableListOf<TransferSide>()
        show(
            filled.copy(
                own = own.copy(categories = emptyList(), categoryId = null, tags = emptyList(), noCategories = true),
                counterpart = other.copy(options = FormOptionsState.Error),
            ),
            TransferFormActions(onRetryOptions = { retried += it }),
        )

        tag("transfer_own_no_categories").assertTextContains("Personal no tiene categorías de gastos activas", substring = true)
        rule.onAllNodesWithTag("transfer_own_options_error").assertCountEquals(0)
        tag("transfer_counterpart_options_retry").performClick()
        assertEquals(listOf(TransferSide.COUNTERPART), retried)
    }

    @Test
    fun whenNoFamilyCanBeChosenItIsExplainedAndSaveIsDisabled() {
        show(filled.copy(families = listOf(viaje), counterpartId = null, counterpart = null))
        tag("transfer_form_no_families").assertTextContains("misma moneda que Personal", substring = true)
        tag("movement_form_save").assertIsNotEnabled()
    }

    @Test
    fun theActionsReportTheirFamily() {
        val calls = mutableListOf<String>()
        show(
            filled,
            TransferFormActions(
                onInvert = { calls += "invertir" },
                onTypeSelect = { calls += it.name },
                onCounterpartSelect = { calls += it },
                onCategorySelect = { side, id -> calls += "$side $id" },
                onTagSelect = { side, id -> calls += "$side $id" },
                onPaymentMethodSelect = { side, id -> calls += "$side $id" },
                onSave = { calls += "guardar" },
            ),
        )

        tag("transfer_form_invert").performClick()
        tag("movement_form_type_${MovementType.INCOME.name}").performClick()
        tag("transfer_form_family_f-2").performClick()
        tag("transfer_own_category_c-1").performClick()
        tag("transfer_counterpart_tag_t-1").performClick()
        tag("transfer_counterpart_payment_m-1").performClick()
        tag("movement_form_save").performClick()

        assertEquals(
            listOf("invertir", "INCOME", "f-2", "OWN c-1", "COUNTERPART t-1", "COUNTERPART m-1", "guardar"),
            calls,
        )
    }

    @Test
    fun whileSavingEverythingIsDisabled() {
        show(filled.copy(isSaving = true))
        for (name in listOf(
            "movement_form_type_EXPENSE", "transfer_form_invert", "transfer_form_family_f-2", "movement_form_amount",
            "movement_form_title", "transfer_own_category_c-1", "transfer_counterpart_payment_m-1", "movement_form_save",
        )) {
            tag(name).assertIsNotEnabled()
        }
    }

    @Test
    fun aFailureOfAFamilyIsAnnouncedWithItsNameAndConsumed() {
        var consumed = 0
        show(
            filled.copy(
                notice = TransferNotice(TransferFailure.Side(TransferSide.COUNTERPART, MovementFailure.CategoryUnavailable), "Casa"),
            ),
            TransferFormActions(onNoticeConsumed = { consumed++ }),
        )
        rule.onNodeWithText("Casa: La categoría elegida ya no está disponible. Elige otra.").assertIsDisplayed()
        assertEquals(1, consumed)
    }

    @Test
    fun withTheLargestFontAndLongNamesNothingIsCutAndSaveIsReachable() {
        val long = "Familia Plata González de la Costa"
        show(
            filled.copy(
                families = listOf(casa.copy(name = long), viaje),
                own = own.copy(familyName = long),
                counterpart = other.copy(familyName = long),
            ),
            fontScale = 2f,
        )
        val screen = rule.onNodeWithTag("transfer_form_screen").getUnclippedBoundsInRoot()
        for (name in listOf(
            "movement_form_type_TRANSFER", "transfer_form_from", "transfer_form_to", "transfer_form_invert",
            "transfer_form_family_f-3", "transfer_own_title", "transfer_counterpart_title", "transfer_form_privacy",
            "movement_form_save",
        )) {
            val bounds = tag(name).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(name, bounds.left >= screen.left && bounds.right <= screen.right)
        }
    }

    // --- Edición (CA-12, CA-13, CA-18) ---

    @Test
    fun editingShowsTheFamiliesWithoutLettingThemChange() {
        show(filled.copy(isEditing = true, families = emptyList()))

        rule.onNodeWithText("Editar transferencia").assertExists()
        rule.onNodeWithTag("transfer_form_from").assertTextEquals("Sale de", "Personal")
        rule.onNodeWithTag("transfer_form_to").assertTextEquals("Entra en", "Casa")
        for (name in listOf("transfer_form_invert", "transfer_form_families", "movement_form_type_TRANSFER")) {
            rule.onAllNodesWithTag(name).assertCountEquals(0)
        }
        tag("movement_form_save").assertIsEnabled().assertTextContains("Guardar cambios")
    }

    @Test
    fun aTransferThatCannotBeReadOffersRetryOnlyWhenItHelps() {
        val calls = mutableListOf<String>()
        var state by mutableStateOf(
            filled.copy(isEditing = true, load = TransferLoad.Failed(TransferFailure.Movement(MovementFailure.Offline))),
        )
        rule.setContent {
            FamilyFinAIAppTheme {
                TransferFormContent(state, TransferFormActions(onRetryLoad = { calls += "retry" }, onClose = { calls += "close" }))
            }
        }
        rule.onAllNodesWithTag("transfer_form_content").assertCountEquals(0)
        rule.onNodeWithTag("transfer_form_load_retry").performClick()

        state = state.copy(load = TransferLoad.Failed(TransferFailure.NotFound))
        rule.onNodeWithText("La transferencia ya no existe.").assertIsDisplayed()
        rule.onAllNodesWithTag("transfer_form_load_retry").assertCountEquals(0)
        rule.onNodeWithTag("transfer_form_load_back").performClick()
        assertEquals(listOf("retry", "close"), calls)

        state = state.copy(load = TransferLoad.Loading)
        rule.onNodeWithTag("transfer_form_loading").assertExists()
    }

    // --- Revisión de una sugerencia de IA (T-26) ---

    private val review = SuggestionReview(ReviewReference.Text("pasé 50 mil a Casa"), lowConfidence = true, otherCurrency = false)

    @Test
    fun reviewingASuggestionShowsItsHeaderConfirmsAndDiscards() {
        val calls = mutableListOf<String>()
        show(
            filled.copy(suggestion = review),
            TransferFormActions(onSave = { calls += "save" }, onDiscardSuggestion = { calls += "discard" }),
        )

        rule.onNodeWithText("Revisar sugerencia").assertIsDisplayed()
        tag("ai_review_badge").assertTextContains("Sugerido por IA")
        rule.onNodeWithText("pasé 50 mil a Casa").assertIsDisplayed()
        tag("ai_review_low_confidence").assertIsDisplayed()
        tag("movement_form_type_TRANSFER").assertIsSelected()
        tag("movement_form_save").assertTextContains("Confirmar").performClick()
        tag("ai_review_discard").performClick()
        assertEquals(listOf("save", "discard"), calls)
        rule.onNodeWithTag("transfer_form_issue").assertDoesNotExist()
    }

    @Test
    fun anUnresolvedFamilyExplainsWhyAndIsAnnounced() {
        var state by mutableStateOf(
            filled.copy(counterpartId = null, counterpart = null, suggestion = review, issue = TransferIssue.AMBIGUOUS_FAMILY),
        )
        rule.setContent { FamilyFinAIAppTheme { TransferFormContent(state, TransferFormActions()) } }

        tag("transfer_form_issue")
            .assertTextContains("No está claro a qué familia te refieres. Elige la otra familia.")
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        rule.onNodeWithTag("transfer_counterpart").assertDoesNotExist()

        state = state.copy(issue = TransferIssue.OTHER_CURRENCY)
        tag("transfer_form_issue").assertTextContains("La familia que mencionas no usa la misma moneda que Personal. Elige otra.")
    }

    @Test
    fun aNewTransferHasNothingFromAi() {
        show(filled)
        rule.onNodeWithTag("ai_review_header").assertDoesNotExist()
        rule.onNodeWithTag("ai_review_discard").assertDoesNotExist()
    }
}
