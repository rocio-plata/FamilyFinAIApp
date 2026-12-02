package com.rocioplata.familyfinaiapp.ui.notifications

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.rocioplata.familyfinaiapp.data.network.ConnectivityObserver
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessResult
import com.rocioplata.familyfinaiapp.domain.family.InvitationsRepository
import com.rocioplata.familyfinaiapp.domain.family.ReceivedInvitation
import com.rocioplata.familyfinaiapp.domain.header.Family
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.header.HeaderData
import com.rocioplata.familyfinaiapp.domain.header.HeaderRefreshResult
import com.rocioplata.familyfinaiapp.domain.header.HeaderRepository
import com.rocioplata.familyfinaiapp.domain.notifications.AppNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationReceivedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationRespondedNotification
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsPage
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsRepository
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsResult
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Recrear la actividad, ir a segundo plano y la semántica de las filas de «Notificaciones» (T-14), con el ViewModel real. */
@RunWith(AndroidJUnit4::class)
class NotificationsLifecycleTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun invitation(id: String) = InvitationReceivedNotification(
        id, Instant.parse("2026-12-01T10:00:00Z"), false,
        ReceivedInvitation(id, "f-$id", "Familia $id", "Carolina", FamilyRole.MEMBER, Instant.parse("2026-12-08T10:00:00Z")),
        InvitationState.PENDING,
    )

    private fun response(id: String, isRead: Boolean = false) =
        InvitationRespondedNotification(id, Instant.parse("2026-11-30T10:00:00Z"), isRead, "f-$id", "Familia $id", "Persona", true)

    private class FakeNotifications(val items: List<AppNotification>) : NotificationsRepository {
        var lists = 0
        override suspend fun list(offset: Int): NotificationsResult<NotificationsPage> {
            lists++
            return NotificationsResult.Success(NotificationsPage(items, null))
        }
        override suspend fun markRead(id: String) = NotificationsResult.Success(Unit)
        override suspend fun markAllRead() = NotificationsResult.Success(Unit)
    }

    private object NoInvitations : InvitationsRepository {
        override suspend fun accept(invitation: ReceivedInvitation): FamilyAccessResult<Unit> = FamilyAccessResult.Success(Unit)
        override suspend fun decline(invitationId: String): FamilyAccessResult<Unit> = FamilyAccessResult.Success(Unit)
    }

    private class FakeHeader : HeaderRepository {
        override val header = MutableStateFlow(HeaderData())
        override suspend fun refresh() = HeaderRefreshResult()
        override suspend fun clear() = Unit
        override suspend fun addFamily(family: Family) = Unit
        override suspend fun removeFamily(familyId: String) = Unit
        override suspend fun setFamilyOrder(orderedIds: List<String>) = Unit
        override suspend fun updateFamily(familyId: String, change: (Family) -> Family) = Unit
        override suspend fun setUnreadNotifications(count: Int) = Unit
        override suspend fun setDisplayName(name: String) = Unit
    }

    private object NoConnectivity : ConnectivityObserver {
        override val isOnline = emptyFlow<Boolean>()
    }

    private lateinit var viewModel: NotificationsViewModel

    // El ViewModel vive fuera de la composición, como en la app: sobrevive a recrear la actividad.
    private fun show(repository: FakeNotifications) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            viewModel = NotificationsViewModel(repository, NoInvitations, FakeHeader(), NoConnectivity)
        }
        setContent()
        rule.waitUntil(5_000) { viewModel.uiState.value.section is NotificationsSection.Content }
    }

    private fun setContent() = rule.setContent {
        FamilyFinAIAppTheme {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }
            NotificationsContent(
                state = state,
                onBack = {},
                onSwitchFamily = {},
                onEventConsumed = viewModel::consumeEvent,
                actions = NotificationsActions(
                    onAccept = viewModel::accept,
                    onDecline = viewModel::requestDecline,
                    onConfirmDecline = viewModel::confirmDecline,
                    onDismissDecline = viewModel::dismissDecline,
                    onRowClick = viewModel::markRead,
                ),
            )
        }
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    @Test
    fun recreatingTheActivityKeepsTheListAndThePendingDeclineDialog() {
        show(FakeNotifications(listOf(invitation("i-1"), response("n-1"))))
        tag("invitation_decline_i-1").performClick()
        rule.onNodeWithText("Rechazar la invitación a Familia i-1").assertIsDisplayed()

        rule.activityRule.scenario.recreate()
        setContent()

        rule.onNodeWithText("Rechazar la invitación a Familia i-1").assertIsDisplayed()
        tag("invitation_family_i-1").assertIsDisplayed()
        assertEquals(invitation("i-1").id, viewModel.uiState.value.pendingDecline?.id)
    }

    @Test
    fun goingToTheBackgroundAndBackReloadsWithoutLosingTheDialog() {
        val repository = FakeNotifications(listOf(invitation("i-1"), response("n-1")))
        show(repository)
        tag("invitation_decline_i-1").performClick()
        val before = repository.lists

        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        rule.waitUntil(5_000) { repository.lists > before }
        rule.onNodeWithText("Rechazar la invitación a Familia i-1").assertIsDisplayed()
        tag("notification_card_n-1").assertIsDisplayed()
    }

    @Test
    fun anUnreadResponseSaysItIsUnreadAndAReadOneSaysItIsRead() {
        show(FakeNotifications(listOf(response("n-1"), response("n-2", isRead = true))))

        tag("notification_card_n-1").assert(hasState("Sin leer"))
        tag("notification_card_n-2").assert(hasState("Leída"))
        tag("notification_unread_n-1").assertIsDisplayed()
    }

    @Test
    fun tappingAnUnreadResponseMakesItReadWithoutLeavingTheScreen() {
        show(FakeNotifications(listOf(response("n-1"))))

        tag("notification_card_n-1").performClick()

        rule.waitUntil(5_000) { onNodes("notification_unread_n-1") == 0 }
        tag("notification_card_n-1").assert(hasState("Leída"))
        tag("notifications_screen").assertIsDisplayed()
    }

    private fun onNodes(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size

    private fun hasState(text: String) = SemanticsMatcher("stateDescription = $text") {
        it.config.getOrNull(SemanticsProperties.StateDescription) == text ||
            it.children.any { child -> child.config.getOrNull(SemanticsProperties.StateDescription) == text }
    }
}

/** El desplazamiento de la lista sobrevive a recrear el estado guardado. */
@RunWith(AndroidJUnit4::class)
class NotificationsScrollRestorationTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun theScrollPositionSurvivesRecreation() {
        val rows = (0 until 40).map {
            ResponseRow("n-$it", Instant.parse("2026-11-30T10:00:00Z"), true, "f-$it", "Familia $it", "Persona", true)
        }
        val state = NotificationsUiState(section = NotificationsSection.Content(rows))
        val restoration = StateRestorationTester(rule)
        restoration.setContent {
            FamilyFinAIAppTheme { NotificationsContent(state = state, onBack = {}, onSwitchFamily = {}, onEventConsumed = {}) }
        }
        rule.onNodeWithTag("notifications_list").performScrollToIndex(39)
        assertTrue(rule.onAllNodesWithTag("notification_card_n-0", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        restoration.emulateSavedInstanceStateRestore()

        rule.onNodeWithTag("notification_card_n-39", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(rule.onAllNodesWithTag("notification_card_n-0", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
    }
}
