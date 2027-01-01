package com.rocioplata.familyfinaiapp.ui.main

import androidx.compose.material3.Text
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private const val OWNER_SELECTOR = "Selector de familia: Familia Plata, Propietario"

@RunWith(AndroidJUnit4::class)
class MainScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun setHost(state: MainUiState, onRetry: () -> Unit = {}) {
        composeTestRule.setContent {
            FamilyFinAIAppTheme { TestMainHost(initial = state, onRetry = onRetry) }
        }
    }

    private val severalFamilies = MainUiState(
        families = contentState(),
        unreadNotifications = 3,
        displayName = "rocío",
    )

    @Test
    fun homeShowsHeaderFabAndAllTabs() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Notificaciones, 3 sin leer")
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Abrir perfil, inicial R").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Agregar").assertIsDisplayed()
        composeTestRule.onNodeWithText("Inicio").assertIsSelected()
        listOf("Inicio", "Movimientos", "Reportes", "Presupuestos", "IA").forEach {
            composeTestRule.onNodeWithText(it).assertIsDisplayed()
        }
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
    }

    @Test
    fun selectorListsFamiliesAndSelectingOneUpdatesHeaderAndHome() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()
        composeTestRule.onNodeWithText("Elegir familia").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Familia Plata, Propietario, seleccionada")
            .assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Familia Gómez, Integrante").performClick()

        composeTestRule.onAllNodesWithText("Elegir familia").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription("Selector de familia: Familia Gómez, Integrante")
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Gómez")
    }

    @Test
    fun backClosesSelectorWithoutChangingFamily() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()
        composeTestRule.onNodeWithText("Elegir familia").assertIsDisplayed()
        pressBack()

        composeTestRule.waitForIdle()
        composeTestRule.onAllNodesWithText("Elegir familia").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
    }

    @Test
    fun aSingleFamilyOpensTheSelector_withManageAndCreate() {
        setHost(MainUiState(families = contentState(listOf(OwnerFamily)), displayName = "rocío"))

        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()

        composeTestRule.onNodeWithText("Elegir familia").assertIsDisplayed()
        composeTestRule.onNodeWithTag("family_manage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("family_selector_create").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("family_handle_f1").assertCountEquals(0)
    }

    @Test
    fun manageInTheSelectorOpensMyFamilyFullScreen_andBackReturnsToTheTab() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()

        composeTestRule.onNodeWithTag("family_manage").performClick()

        composeTestRule.onNodeWithTag("family_manage_screen").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Elegir familia").assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(OWNER_SELECTOR).assertCountEquals(0)
        composeTestRule.onNodeWithTag("family_route_back").performClick()
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
        composeTestRule.onNodeWithText("Inicio").assertIsSelected()
    }

    @Test
    fun createInTheSelectorOpensTheCreateScreen_andTheSystemBackReturns() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()

        composeTestRule.onNodeWithTag("family_selector_create").performClick()

        composeTestRule.onNodeWithTag("family_create_screen").assertIsDisplayed()
        pressBack()
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
    }

    @Test
    fun theSelectorListsEveryFamilyWithRoleAndOnlyTheActiveOneCanBeManaged() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()

        composeTestRule.onNodeWithContentDescription("Familia Plata, Propietario, seleccionada").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Familia Gómez, Integrante").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("family_manage").assertCountEquals(1)
    }

    @Test
    fun theBellOpensTheInvitations_withPending() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription("Notificaciones, 3 sin leer").performClick()

        composeTestRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("family_route_back").performClick()
        composeTestRule.onNodeWithContentDescription("Notificaciones, 3 sin leer").assertIsDisplayed()
    }

    @Test
    fun theBellOpensTheInvitations_alsoWithoutPending() {
        setHost(MainUiState(families = contentState(), unreadNotifications = 0))

        composeTestRule.onNodeWithContentDescription("Notificaciones").performClick()

        composeTestRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
    }

    @Test
    fun theBellIsAtLeast48dp() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription("Notificaciones, 3 sin leer")
            .assertTouchHeightIsEqualTo(48.dp).assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun theBellOpensTheInvitationsFromAnyTab() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithText("Reportes").performClick()

        composeTestRule.onNodeWithContentDescription("Notificaciones, 3 sin leer").performClick()
        composeTestRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
        pressBack()

        composeTestRule.onNodeWithText("Reportes").assertIsSelected()
    }

    // --- Sin familias (RF-24) ---

    private val noFamilies = MainUiState(families = FamiliesState.NoData, unreadNotifications = 2, displayName = "rocío")

    @Test
    fun withoutFamilies_everyTabShowsTheMessageWithCreateAndInvitations_andNoAddButton() {
        setHost(noFamilies)

        listOf("Inicio", "Movimientos", "Reportes", "Presupuestos", "IA").forEach { tab ->
            composeTestRule.onNodeWithText(tab).performClick()
            composeTestRule.onNodeWithTag("no_families_content").assertIsDisplayed()
            composeTestRule.onNodeWithText("Todavía no perteneces a ninguna familia").assertIsDisplayed()
            composeTestRule.onNodeWithTag("no_families_create").assertIsDisplayed()
            composeTestRule.onNodeWithTag("no_families_notifications").assertIsDisplayed()
            composeTestRule.onAllNodesWithContentDescription("Agregar").assertCountEquals(0)
        }
    }

    @Test
    fun withoutFamilies_theHeaderSaysSo_andTheBellStillWorks() {
        setHost(noFamilies)

        composeTestRule.onNodeWithContentDescription("Sin familias").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Notificaciones, 2 sin leer").performClick()
        composeTestRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
    }

    @Test
    fun withoutFamilies_createAndSeeInvitationsOpenTheirScreens() {
        setHost(noFamilies)

        composeTestRule.onNodeWithTag("no_families_create").performClick()
        composeTestRule.onNodeWithTag("family_create_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("family_route_back").performClick()
        composeTestRule.onNodeWithTag("no_families_notifications").performClick()
        composeTestRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
    }

    @Test
    fun withFamilies_theNoFamiliesMessageIsNotShown() {
        setHost(severalFamilies)

        composeTestRule.onAllNodesWithTag("no_families_content").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription("Agregar").assertIsDisplayed()
    }

    // --- Aviso (RF-22) ---

    @Test
    fun aFamilyDeletedNotice_isShown() {
        setHost(severalFamilies.copy(notice = MainNotice.FamilyDeleted("Familia Gómez")))

        composeTestRule.onNodeWithText("Se eliminó «Familia Gómez»").assertIsDisplayed()
    }

    @Test
    fun aNoLongerMemberNotice_isShownOnceAndConfirmed() {
        setHost(severalFamilies.copy(notice = MainNotice.NoLongerMember("Familia Gómez")))

        composeTestRule.onNodeWithText("Ya no perteneces a Familia Gómez").assertIsDisplayed()
    }

    @Test
    fun aNoticeWithoutAFamilyName_usesTheGenericText() {
        setHost(severalFamilies.copy(notice = MainNotice.NoLongerMember("")))

        composeTestRule.onNodeWithText("Ya no perteneces a esa familia").assertIsDisplayed()
    }

    @Test
    fun noInvitationsShowsNoCounter() {
        setHost(MainUiState(families = contentState(), unreadNotifications = 0))

        composeTestRule.onNodeWithContentDescription("Notificaciones").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("0").assertCountEquals(0)
    }

    @Test
    fun singleInvitationUsesSingularDescription() {
        setHost(MainUiState(families = contentState(), unreadNotifications = 1))

        composeTestRule.onNodeWithContentDescription("Notificaciones, 1 sin leer")
            .assertIsDisplayed()
    }

    @Test
    fun counterShowsTheUnreadNumberWithoutUpperLimit() {
        setHost(MainUiState(families = contentState(), unreadNotifications = 100))

        // El número visible queda fuera del árbol de semántica (`clearAndSetSemantics`): lo anuncia la etiqueta.
        composeTestRule.onNodeWithContentDescription("Notificaciones, 100 sin leer").assertIsDisplayed()
    }

    @Test
    fun localChangesIconOnlyWhenFlagged() {
        setHost(MainUiState(families = contentState()))
        composeTestRule.onAllNodesWithContentDescription("Cambios solo en este dispositivo")
            .assertCountEquals(0)
    }

    @Test
    fun localChangesIconShownWhenFlagged() {
        setHost(MainUiState(families = contentState(), hasLocalChanges = true))
        composeTestRule.onNodeWithContentDescription("Cambios solo en este dispositivo")
            .assertIsDisplayed()
    }

    @Test
    fun errorStateOffersRetry() {
        var retries = 0
        setHost(MainUiState(families = FamiliesState.Error), onRetry = { retries++ })

        composeTestRule.onNodeWithContentDescription(
            "No se pudieron cargar las familias. Toca para reintentar",
        ).performClick()

        assertEquals(1, retries)
    }

    @Test
    fun staleBannerOnlyWhenStale() {
        setHost(MainUiState(families = contentState(isStale = true)))
        composeTestRule.onNodeWithText(
            "Los datos podrían estar desactualizados. Conéctate para actualizarlos.",
        ).assertIsDisplayed()
    }

    @Test
    fun everyTabShowsTitleWithActiveFamilyAndOnlyMovementsHasFab() {
        setHost(severalFamilies)

        listOf(
            MainDestination.Movements,
            MainDestination.Reports,
            MainDestination.Budgets,
            MainDestination.Assistant,
        ).forEach { destination ->
            composeTestRule.onNodeWithText(context.getString(destination.labelRes)).performClick()
            composeTestRule.onNodeWithTag("tab_placeholder_${destination.name}").assertIsDisplayed()
            composeTestRule.onNodeWithText("${context.getString(destination.labelRes)} · Familia Plata")
                .assertIsDisplayed()
            composeTestRule.onAllNodesWithContentDescription("Agregar")
                .assertCountEquals(if (destination == MainDestination.Movements) 1 else 0)
        }
    }

    @Test
    fun budgetsTabShowsItsContentWithoutFab() {
        composeTestRule.setContent {
            FamilyFinAIAppTheme {
                TestMainHost(
                    initial = severalFamilies,
                    budgetsContent = { modifier -> Text("Contenido", modifier = modifier.testTag("test_budgets")) },
                )
            }
        }

        composeTestRule.onNodeWithText("Presupuestos").performClick()

        composeTestRule.onNodeWithTag("test_budgets").assertIsDisplayed()
        composeTestRule.onNodeWithTag("tab_placeholder_Budgets").assertDoesNotExist()
        composeTestRule.onAllNodesWithContentDescription("Agregar").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
    }

    @Test
    fun fabOpensNewMovementFromHomeAndFromMovementsAndBackReturnsToTheTab() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription("Agregar").performClick()
        composeTestRule.onNodeWithTag("movement_create_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nuevo movimiento").assertIsDisplayed()
        composeTestRule.onAllNodesWithContentDescription("Agregar").assertCountEquals(0)
        composeTestRule.onNodeWithTag("movement_back").performClick()
        composeTestRule.onNodeWithText("Inicio").assertIsSelected()

        composeTestRule.onNodeWithText("Movimientos").performClick()
        composeTestRule.onNodeWithContentDescription("Agregar").performClick()
        composeTestRule.onNodeWithTag("movement_create_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("movement_back").performClick()
        composeTestRule.onNodeWithText("Movimientos").assertIsSelected()
    }

    @Test
    fun changingFamilyUpdatesActiveTab() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithText("Reportes").performClick()
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()
        composeTestRule.onNodeWithContentDescription("Familia Gómez, Integrante").performClick()

        composeTestRule.onNodeWithText("Reportes · Familia Gómez").assertIsDisplayed()
        composeTestRule.onNodeWithText("Reportes").assertIsSelected()
    }

    // --- Gestión de categorías (005, T-13) ---

    @Test
    fun homeShowsTheDashboardOfTheActiveFamilyWithItsCategoriesManageLink() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
        composeTestRule.onNodeWithTag("dashboard_breakdown_card").assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_manage_categories").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun homeNoLongerShowsTheCategoriesSectionNorTheProvisionalText() {
        setHost(severalFamilies)

        composeTestRule.onAllNodesWithText("Categorías").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Inicio · Familia Plata").assertCountEquals(0)
        composeTestRule.onNodeWithText("Gastos por categoría").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun homeScrollsToReachThePaymentMethodsSectionBelowTheDashboard() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithText("Medios de pago").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_manage_payment_methods").assertIsDisplayed()
    }

    @Test
    fun tappingACategoryOfTheDashboardOpensTheNewMovementScreenFullScreen() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithTag("dashboard_category_c-food").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("movement_create_screen").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("home_content").assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription(OWNER_SELECTOR).assertCountEquals(0)
    }

    @Test
    fun theDashboardIsRebuiltWhenTheFamilyChanges() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")

        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).performClick()
        composeTestRule.onNodeWithContentDescription("Familia Gómez, Integrante").performClick()

        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Gómez")
        composeTestRule.onNodeWithTag("dashboard_breakdown_card").assertIsDisplayed()
    }

    @Test
    fun manageIsHiddenWhenThereIsNoActiveFamily() {
        setHost(MainUiState(families = FamiliesState.Loading))

        composeTestRule.onAllNodesWithText("Gestionar").assertCountEquals(0)
        composeTestRule.onAllNodesWithText("Categorías").assertCountEquals(0)
    }

    @Test
    fun manageOpensCategoriesFullScreenWithoutHeaderNorTabs() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithTag("home_manage_categories").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("categories_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Categorías").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Volver").assertIsDisplayed()
        composeTestRule.onAllNodesWithContentDescription(OWNER_SELECTOR).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription("Abrir perfil, inicial R").assertCountEquals(0)
        listOf("Inicio", "Movimientos", "Reportes", "Presupuestos", "IA").forEach {
            composeTestRule.onAllNodesWithText(it).assertCountEquals(0)
        }
        composeTestRule.onAllNodesWithContentDescription("Agregar").assertCountEquals(0)
    }

    @Test
    fun theArrowReturnsToHomeWithHeaderAndTabs() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithTag("home_manage_categories").performScrollTo().performClick()

        composeTestRule.onNodeWithContentDescription("Volver").performClick()

        composeTestRule.onAllNodesWithTag("categories_screen").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
        composeTestRule.onNodeWithText("Inicio").assertIsSelected()
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
    }

    @Test
    fun theSystemBackGestureReturnsToHome() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithTag("home_manage_categories").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("categories_screen").assertIsDisplayed()

        pressBack()

        composeTestRule.onAllNodesWithTag("categories_screen").assertCountEquals(0)
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
    }

    @Test
    fun categoriesBackArrowHasATouchTargetOfAtLeast48dp() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithTag("home_manage_categories").performScrollTo().performClick()

        // El área táctil (no el tamaño visual de 40 dp) es la que debe llegar a 48 dp.
        composeTestRule.onNodeWithTag("categories_back")
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
    }

    // --- Gestión de medios de pago (006, T-09) ---

    @Test
    fun homeShowsPaymentMethodsSectionBelowTheDashboard() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithText("Medios de pago").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("home_manage_payment_methods").assertIsDisplayed()
        val paymentTop = composeTestRule.onNodeWithText("Medios de pago").fetchSemanticsNode().positionInRoot.y
        val categories = composeTestRule.onNodeWithTag("dashboard_categories").fetchSemanticsNode()
        val categoriesBottom = categories.positionInRoot.y + categories.size.height
        assertTrue("«Medios de pago» debe estar debajo de las categorías", paymentTop >= categoriesBottom)
        composeTestRule.onAllNodesWithText("Medios de pago").assertCountEquals(1)
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
    }

    @Test
    fun theTwoManageLinksAreToldApartByTheScreenReader() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription("Gestionar medios de pago").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Gestionar categorías").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun paymentMethodsSectionIsHiddenWhenThereIsNoActiveFamily() {
        setHost(MainUiState(families = FamiliesState.Loading))

        composeTestRule.onAllNodesWithText("Medios de pago").assertCountEquals(0)
        composeTestRule.onAllNodesWithTag("home_manage_payment_methods").assertCountEquals(0)
    }

    @Test
    fun managePaymentMethodsOpensFullScreenWithoutHeaderNorTabs() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithTag("home_manage_payment_methods").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("payment_methods_screen").assertIsDisplayed()
        composeTestRule.onAllNodesWithTag("categories_screen").assertCountEquals(0)
        composeTestRule.onNodeWithText("Medios de pago").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Volver").assertIsDisplayed()
        composeTestRule.onAllNodesWithContentDescription(OWNER_SELECTOR).assertCountEquals(0)
        composeTestRule.onAllNodesWithContentDescription("Abrir perfil, inicial R").assertCountEquals(0)
        listOf("Inicio", "Movimientos", "Reportes", "Presupuestos", "IA").forEach {
            composeTestRule.onAllNodesWithText(it).assertCountEquals(0)
        }
        composeTestRule.onAllNodesWithContentDescription("Agregar").assertCountEquals(0)
    }

    @Test
    fun thePaymentMethodsArrowReturnsToHomeWithHeaderAndTabs() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithTag("home_manage_payment_methods").performScrollTo().performClick()

        composeTestRule.onNodeWithContentDescription("Volver").performClick()

        composeTestRule.onAllNodesWithTag("payment_methods_screen").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
    }

    @Test
    fun theSystemBackGestureReturnsFromPaymentMethodsToHome() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithTag("home_manage_payment_methods").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("payment_methods_screen").assertIsDisplayed()

        pressBack()

        composeTestRule.onAllNodesWithTag("payment_methods_screen").assertCountEquals(0)
        composeTestRule.onNodeWithTag("test_dashboard_family").assertTextEquals("Familia Plata")
        composeTestRule.onNodeWithContentDescription(OWNER_SELECTOR).assertIsDisplayed()
    }

    @Test
    fun paymentMethodsBackArrowHasATouchTargetOfAtLeast48dp() {
        setHost(severalFamilies)
        composeTestRule.onNodeWithTag("home_manage_payment_methods").performScrollTo().performClick()

        composeTestRule.onNodeWithTag("payment_methods_back")
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun manageLinksHaveATouchTargetOfAtLeast48dp() {
        setHost(severalFamilies)

        // El área táctil (no el tamaño visual de 40 dp del botón) es la que debe llegar a 48 dp.
        listOf("home_manage_payment_methods", "home_manage_categories").forEach {
            composeTestRule.onNodeWithTag(it).performScrollTo().assertTouchHeightIsEqualTo(48.dp).assertWidthIsAtLeast(48.dp)
        }
    }

    // --- Perfil (011, T-06) ---

    private val tabs = listOf("Inicio", "Movimientos", "Reportes", "Presupuestos", "IA")

    @Test
    fun avatarIsAButtonThatOpensTheProfile() {
        setHost(severalFamilies)

        composeTestRule.onNodeWithContentDescription("Abrir perfil, inicial R")
            .assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun avatarWithoutANameIsStillLabelledOpenProfile() {
        setHost(severalFamilies.copy(displayName = null))

        composeTestRule.onNodeWithContentDescription("Abrir perfil").assertHasClickAction()
    }

    @Test
    fun avatarOpensTheProfileFromEveryTabWithoutHeaderNorTabs_andBackReturnsToThatTab() {
        setHost(severalFamilies)

        for (tab in tabs) {
            composeTestRule.onNodeWithText(tab).performClick()
            composeTestRule.onNodeWithContentDescription("Abrir perfil, inicial R").performClick()

            composeTestRule.onNodeWithTag("profile_screen").assertIsDisplayed()
            composeTestRule.onNodeWithText("Perfil").assertIsDisplayed()
            composeTestRule.onAllNodesWithContentDescription(OWNER_SELECTOR).assertCountEquals(0)
            composeTestRule.onAllNodesWithContentDescription("Abrir perfil, inicial R").assertCountEquals(0)
            tabs.forEach { composeTestRule.onAllNodesWithText(it).assertCountEquals(0) }
            composeTestRule.onAllNodesWithContentDescription("Agregar").assertCountEquals(0)

            composeTestRule.onNodeWithTag("profile_back").performClick()

            composeTestRule.onAllNodesWithTag("profile_screen").assertCountEquals(0)
            composeTestRule.onNodeWithText(tab).assertIsSelected()
        }
    }

    @Test
    fun avatarOpensTheProfileWithoutFamilies_andTheSystemBackReturns() {
        setHost(MainUiState(families = FamiliesState.NoData, displayName = "rocío"))

        composeTestRule.onNodeWithContentDescription("Abrir perfil, inicial R").performClick()
        composeTestRule.onNodeWithTag("profile_screen").assertIsDisplayed()

        pressBack()

        composeTestRule.onAllNodesWithTag("profile_screen").assertCountEquals(0)
        composeTestRule.onNodeWithContentDescription("Abrir perfil, inicial R").assertIsDisplayed()
    }
}
