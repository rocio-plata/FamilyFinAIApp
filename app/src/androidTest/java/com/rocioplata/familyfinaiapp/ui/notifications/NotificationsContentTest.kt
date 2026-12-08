package com.rocioplata.familyfinaiapp.ui.notifications

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.espresso.Espresso.pressBack
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rocioplata.familyfinaiapp.domain.family.FamilyAccessFailure
import com.rocioplata.familyfinaiapp.domain.header.FamilyRole
import com.rocioplata.familyfinaiapp.domain.notifications.InvitationState
import com.rocioplata.familyfinaiapp.domain.notifications.NotificationsFailure
import com.rocioplata.familyfinaiapp.ui.theme.FamilyFinAIAppTheme
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationsContentTest {
    @get:Rule
    val rule = createComposeRule()

    private val gomez = InvitationRow(
        "i-1", Instant.parse("2026-11-29T12:00:00Z"), false, "f-1", "Familia Gómez", "Carolina",
        FamilyRole.OWNER, Instant.parse("2026-12-06T12:00:00Z"), InvitationState.PENDING,
    )
    private val depto = InvitationRow(
        "i-2", Instant.parse("2026-11-28T12:00:00Z"), true, "f-2", "Departamento", null,
        FamilyRole.MEMBER, Instant.parse("2026-12-05T12:00:00Z"), InvitationState.PENDING,
    )
    private val accepted = ResponseRow("n-1", Instant.parse("2026-11-27T12:00:00Z"), false, "f-3", "Casa Playa", "Luis", true)
    private val declined = ResponseRow("n-2", Instant.parse("2026-11-26T12:00:00Z"), true, "f-4", "Oficina", null, false)

    /** Hace de ViewModel: el estado vive fuera de la composición, como en la app. */
    private class Holder(initial: NotificationsUiState) {
        var state by mutableStateOf(initial)
        val accepted = mutableListOf<String>()
        val declined = mutableListOf<String>()
        val clicked = mutableListOf<String>()
        var confirmed = 0
        var kept = 0
        var retries = 0
        var markAll = 0
        var loadMore = 0
        var retryLoadMore = 0
        var backs = 0
        var consumed = 0
        val switched = mutableListOf<String>()
    }

    private fun content(vararg rows: NotificationRow, nextOffset: Int? = null, isLoadingMore: Boolean = false, loadMoreFailure: NotificationsFailure? = null) =
        NotificationsUiState(section = NotificationsSection.Content(rows.toList(), nextOffset, isLoadingMore, loadMoreFailure))

    private fun show(state: NotificationsUiState, fontScale: Float? = null): Holder {
        val holder = Holder(state)
        rule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale ?: base.fontScale)) {
                FamilyFinAIAppTheme { Host(holder) }
            }
        }
        return holder
    }

    @androidx.compose.runtime.Composable
    private fun Host(holder: Holder) {
        NotificationsContent(
            state = holder.state,
            onBack = { holder.backs++ },
            onSwitchFamily = { holder.switched += it },
            onEventConsumed = {
                holder.consumed++
                holder.state = holder.state.copy(event = null)
            },
            actions = NotificationsActions(
                onAccept = { holder.accepted += it },
                onDecline = { id ->
                    holder.declined += id
                    val row = (holder.state.section as NotificationsSection.Content).rows.first { it.id == id } as InvitationRow
                    holder.state = holder.state.copy(pendingDecline = row)
                },
                onConfirmDecline = { holder.confirmed++ },
                onDismissDecline = {
                    holder.kept++
                    holder.state = holder.state.copy(pendingDecline = null)
                },
                onRetry = { holder.retries++ },
                onRowClick = { holder.clicked += it },
                onMarkAllRead = { holder.markAll++ },
                onLoadMore = { holder.loadMore++ },
                onRetryLoadMore = { holder.retryLoadMore++ },
            ),
        )
    }

    private fun tag(value: String) = rule.onNodeWithTag(value, useUnmergedTree = true)

    private fun count(value: String) = rule.onAllNodesWithTag(value, useUnmergedTree = true).fetchSemanticsNodes().size

    // --- Filas ---

    @Test
    fun showsTheRowsInTheGivenOrder() {
        show(content(gomez, accepted, declined))

        val first = tag("invitation_card_i-1").getUnclippedBoundsInRoot().top
        val second = tag("notification_card_n-1").getUnclippedBoundsInRoot().top
        val third = tag("notification_card_n-2").getUnclippedBoundsInRoot().top
        assertTrue(first < second && second < third)
        rule.onNodeWithText("Notificaciones").assertIsDisplayed()
    }

    @Test
    fun theInvitationCardShowsFamilyInviterRoleAndExpiry() {
        show(content(gomez, depto))

        tag("invitation_family_i-1").assertTextEquals("Familia Gómez")
        tag("invitation_by_i-1").assertTextEquals("Te invita Carolina")
        tag("invitation_expiry_i-1").assertTextContains("Vence el ", substring = true).assertTextContains("2026", substring = true)
        rule.onNodeWithText("Propietario").assertIsDisplayed()
        rule.onNodeWithText("Integrante").assertIsDisplayed()
    }

    @Test
    fun anInviterWithoutNameShowsAGenericText() {
        show(content(depto, gomez.copy(invitedByName = "  ")))

        tag("invitation_by_i-2").assertTextEquals("Te invita un miembro de la familia")
        tag("invitation_by_i-1").assertTextEquals("Te invita un miembro de la familia")
    }

    @Test
    fun theResponsesNameWhoAnsweredAndTheFamily() {
        show(content(accepted, declined))

        tag("notification_text_n-1").assertTextEquals("Luis aceptó tu invitación a Casa Playa")
        tag("notification_text_n-2").assertTextEquals("Alguien rechazó tu invitación a Oficina")
    }

    @Test
    fun unreadIsShownWithTextAndNotOnlyWithColor() {
        show(content(gomez, depto, accepted, declined))

        tag("notification_unread_i-1").assertTextEquals("Sin leer")
        tag("notification_unread_n-1").assertTextEquals("Sin leer")
        assertEquals(0, count("notification_unread_i-2"))
        assertEquals(0, count("notification_unread_n-2"))
    }

    @Test
    fun anInvitationThatIsNoLongerPendingOffersNoActionsAndSaysHowItEnded() {
        show(
            content(
                gomez.copy(id = "a", state = InvitationState.ACCEPTED),
                gomez.copy(id = "d", state = InvitationState.DECLINED),
                gomez.copy(id = "r", state = InvitationState.REVOKED),
                gomez.copy(id = "e", state = InvitationState.EXPIRED),
            ),
        )

        tag("invitation_outcome_a").assertTextEquals("Aceptaste esta invitación")
        tag("invitation_outcome_d").assertTextEquals("Rechazaste esta invitación")
        tag("invitation_outcome_r").assertTextEquals("Esta invitación fue cancelada")
        tag("invitation_outcome_e").assertTextEquals("Esta invitación venció")
        listOf("a", "d", "r", "e").forEach {
            assertEquals(0, count("invitation_accept_$it"))
            assertEquals(0, count("invitation_decline_$it"))
        }
    }

    @Test
    fun aPendingInvitationOffersActionsAndNoOutcome() {
        show(content(gomez))

        tag("invitation_accept_i-1").assertIsDisplayed()
        tag("invitation_decline_i-1").assertIsDisplayed()
        assertEquals(0, count("invitation_outcome_i-1"))
    }

    @Test
    fun theResponsesHaveNoActions() {
        show(content(accepted))

        rule.onAllNodesWithText("Aceptar").assertCountEquals(0)
        rule.onAllNodesWithText("Rechazar").assertCountEquals(0)
    }

    // --- Leer ---

    @Test
    fun tappingAnUnreadResponseReportsIt() {
        val holder = show(content(accepted, declined))

        tag("notification_card_n-1").performClick()

        assertEquals(listOf("n-1"), holder.clicked)
    }

    @Test
    fun aReadResponseIsNotTappable() {
        val holder = show(content(accepted, declined))

        tag("notification_card_n-2").performClick()

        assertTrue(holder.clicked.isEmpty())
    }

    @Test
    fun markAllShowsOnlyWithUnreadResponses() {
        show(content(gomez, declined))

        assertEquals(0, count("notifications_mark_all"))
    }

    @Test
    fun markAllCallsBack() {
        val holder = show(content(gomez, accepted))

        rule.onNodeWithText("Marcar todas como leídas").performClick()

        assertEquals(1, holder.markAll)
    }

    @Test
    fun whileMarkingAllTheButtonsAreDisabled() {
        show(content(gomez, accepted).copy(isMarkingAll = true))

        tag("notifications_mark_all").assertIsNotEnabled()
        tag("invitation_accept_i-1").assertIsNotEnabled()
        tag("invitation_decline_i-1").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Marcando como leídas…").assertIsDisplayed()
    }

    // --- Paginación ---

    @Test
    fun withMoreAvailableTheFooterAsksForTheNextPage() {
        val holder = show(content(accepted, nextOffset = 20))

        rule.waitUntil(5_000) { holder.loadMore >= 1 }
        tag("notifications_load_more_loading").assertIsDisplayed()
    }

    @Test
    fun withoutMoreThereIsNoFooter() {
        val holder = show(content(accepted))

        assertEquals(0, count("notifications_footer"))
        assertEquals(0, holder.loadMore)
    }

    @Test
    fun whileLoadingMoreTheFooterShowsTheIndicatorAndAsksNothing() {
        val holder = show(content(accepted, nextOffset = 20, isLoadingMore = true))

        rule.onNodeWithContentDescription("Cargando más notificaciones…").assertIsDisplayed()
        assertEquals(0, holder.loadMore)
    }

    @Test
    fun aFailedExtraPageOffersRetryAndDoesNotAskAgainByItself() {
        val holder = show(content(accepted, nextOffset = 20, loadMoreFailure = NotificationsFailure.Network))

        rule.onNodeWithText("No se pudieron cargar más notificaciones.").assertIsDisplayed()
        tag("notifications_load_more_retry").performClick()

        assertEquals(1, holder.retryLoadMore)
        assertEquals(0, holder.loadMore)
    }

    // --- Estados ---

    @Test
    fun showsTheLoadingIndicator() {
        show(NotificationsUiState())

        tag("notifications_loading").assertIsDisplayed()
    }

    @Test
    fun showsTheEmptyMessage() {
        show(NotificationsUiState(section = NotificationsSection.Empty))

        rule.onNodeWithText("No tienes notificaciones").assertIsDisplayed()
        rule.onNodeWithText("Aquí verás las invitaciones que recibes y las respuestas a las que envías.").assertIsDisplayed()
    }

    @Test
    fun showsTheErrorWithRetry() {
        val holder = show(NotificationsUiState(section = NotificationsSection.Error(NotificationsFailure.Network)))

        tag("notifications_error").assertTextEquals("No se pudo completar la acción. Revisa tu conexión e inténtalo de nuevo.")
        tag("notifications_retry").performClick()
        assertEquals(1, holder.retries)
    }

    @Test
    fun theOfflineErrorHasItsOwnMessage() {
        show(NotificationsUiState(section = NotificationsSection.Error(NotificationsFailure.Offline)))

        tag("notifications_error").assertTextEquals("Necesitas conexión para ver tus notificaciones.")
    }

    @Test
    fun refreshingKeepsTheListAndShowsTheIndicator() {
        show(content(gomez).copy(isRefreshing = true))

        tag("notifications_refreshing").assertIsDisplayed()
        tag("invitation_family_i-1").assertIsDisplayed()
    }

    // --- Aceptar y rechazar ---

    @Test
    fun acceptCallsBackWithTheInvitation() {
        val holder = show(content(gomez, depto))

        tag("invitation_accept_i-2").performClick()

        assertEquals(listOf("i-2"), holder.accepted)
    }

    @Test
    fun whileOneIsBeingAnsweredAllTheButtonsAreDisabled() {
        show(content(gomez, depto).copy(busyId = "i-1"))

        tag("invitation_accept_i-1").assertIsNotEnabled()
        tag("invitation_decline_i-1").assertIsNotEnabled()
        tag("invitation_accept_i-2").assertIsNotEnabled()
        tag("invitation_decline_i-2").assertIsNotEnabled()
        rule.onNodeWithContentDescription("Respondiendo la invitación…").assertIsDisplayed()
    }

    @Test
    fun withoutAnOperationTheButtonsAreEnabled() {
        show(content(gomez))

        tag("invitation_accept_i-1").assertIsEnabled()
        tag("invitation_decline_i-1").assertIsEnabled()
    }

    @Test
    fun declineAsksForConfirmationAndWarnsAboutANewInvitation() {
        val holder = show(content(gomez, depto))

        tag("invitation_decline_i-1").performClick()

        rule.onNodeWithText("Rechazar la invitación a Familia Gómez").assertIsDisplayed()
        rule.onNodeWithText("Si cambias de opinión, necesitarás que te envíen una invitación nueva.").assertIsDisplayed()
        assertEquals(0, holder.confirmed)
        tag("notifications_decline_confirm").performClick()
        assertEquals(1, holder.confirmed)
    }

    @Test
    fun cancellingTheDeclineDoesNotConfirm() {
        val holder = show(content(gomez))

        tag("invitation_decline_i-1").performClick()
        tag("notifications_decline_cancel").performClick()

        assertEquals(1, holder.kept)
        assertEquals(0, holder.confirmed)
        assertTrue(rule.onAllNodesWithTag("notifications_decline_dialog").fetchSemanticsNodes().isEmpty())
    }

    // --- Avisos ---

    @Test
    fun theAcceptedNoticeOffersToSwitchToTheFamily() {
        val holder = show(content(depto).copy(event = NotificationsEvent.Accepted("f-1", "Familia Gómez")))

        rule.onNodeWithText("Ahora eres parte de Familia Gómez").assertIsDisplayed()
        rule.onNodeWithText("Cambiar a esta familia").performClick()

        rule.waitUntil(5_000) { holder.switched.isNotEmpty() }
        assertEquals(listOf("f-1"), holder.switched)
        rule.waitUntil(5_000) { holder.consumed == 1 }
    }

    @Test
    fun ignoringTheNoticeDoesNotSwitchTheFamily() {
        val holder = show(content(depto).copy(event = NotificationsEvent.Accepted("f-1", "Familia Gómez")))

        rule.onNodeWithText("Ahora eres parte de Familia Gómez").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(SNACKBAR_LONG_MILLIS)
        rule.waitUntil(5_000) { holder.consumed == 1 }

        assertTrue(holder.switched.isEmpty())
    }

    @Test
    fun aRespondFailureShowsItsMessageAndIsConsumed() {
        val holder = show(content(gomez).copy(event = NotificationsEvent.RespondFailed(FamilyAccessFailure.InvitationExpired)))

        rule.onNodeWithText("La invitación venció.").assertIsDisplayed()
        rule.mainClock.advanceTimeBy(SNACKBAR_SHORT_MILLIS)
        rule.waitUntil(5_000) { holder.consumed == 1 }
    }

    @Test
    fun aReadFailureShowsItsMessage() {
        show(content(accepted).copy(event = NotificationsEvent.Failed(NotificationsFailure.Offline)))

        rule.onNodeWithText("Necesitas conexión para ver tus notificaciones.").assertIsDisplayed()
    }

    @Test
    fun theDeclinedNoticeIsShown() {
        show(NotificationsUiState(section = NotificationsSection.Empty, event = NotificationsEvent.Declined))

        rule.onNodeWithText("Invitación rechazada").assertIsDisplayed()
    }

    // --- Accesibilidad y navegación ---

    @Test
    fun theButtonsDescribeTheFamilyAndMeetTheTouchTarget() {
        show(content(gomez, accepted))

        rule.onNodeWithContentDescription("Aceptar la invitación a Familia Gómez").assertIsDisplayed()
        rule.onNodeWithContentDescription("Rechazar la invitación a Familia Gómez").assertIsDisplayed()
        tag("invitation_accept_i-1").assertTouchHeightIsEqualTo(48.dp)
        tag("invitation_decline_i-1").assertTouchHeightIsEqualTo(48.dp)
        tag("notifications_mark_all").assertTouchHeightIsEqualTo(48.dp)
        tag("family_route_back").assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun theBackArrowAndTheBackGestureClose() {
        val holder = show(content(gomez))

        tag("family_route_back").performClick()
        assertEquals(1, holder.backs)
        pressBack()
        rule.waitForIdle()
        assertEquals(2, holder.backs)
    }

    @Test
    fun withTheLargestFontEverythingStaysReachable() {
        show(content(gomez.copy(familyName = "Familia Gómez de la Costa y Asociados del Sur"), depto, accepted), fontScale = 2f)

        tag("invitation_accept_i-1").performScrollTo().assertIsDisplayed()
        tag("invitation_decline_i-1").performScrollTo().assertIsDisplayed()
        tag("invitation_accept_i-2").performScrollTo().assertIsDisplayed()
        tag("invitation_decline_i-2").performScrollTo().assertIsDisplayed()
        tag("notification_text_n-1").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theListSurvivesRecreation() {
        val restoration = StateRestorationTester(rule)
        val holder = Holder(content(gomez, accepted).copy(pendingDecline = gomez))
        restoration.setContent { FamilyFinAIAppTheme { Host(holder) } }

        restoration.emulateSavedInstanceStateRestore()

        tag("invitation_family_i-1").assertIsDisplayed()
        tag("notification_text_n-1").assertIsDisplayed()
        rule.onNodeWithText("Rechazar la invitación a Familia Gómez").assertIsDisplayed()
    }

    private companion object {
        /**
         * Duración de `SnackbarDuration.Short` y `Long` en Material 3. El aviso cuenta con el reloj virtual de la prueba, que
         * `waitUntil` solo avanza un fotograma por consulta: en el emulador 4 o 10 s virtuales tardan más que el tiempo real
         * de espera, así que se avanza el reloj de una vez.
         */
        const val SNACKBAR_SHORT_MILLIS = 4_000L
        const val SNACKBAR_LONG_MILLIS = 10_000L
    }
}
