package com.novelrealm.mobile.app.root

import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.preferences.AppTheme
import com.novelrealm.mobile.core.data.preferences.AppThemeChoice
import com.novelrealm.mobile.core.network.CommunityTerms
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.OpenedPushRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.shade.LOCAL_NOTIFICATION_ID
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.data.preferences.ThemeMode
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.preference.settings.UiPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private const val TOKEN = "header.payload.signature"
private const val PSEUDO = "Lectrice"

class AppRootViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val markedRead = mutableListOf<Long>()
    private val notificationApi = FakeNotificationApi().apply { onMarkRead = { markedRead += it } }

    @After
    fun closeTheRules() {
        CommunityTerms.active?.close()
    }

    @Test
    fun theRootFollowsTheSessionWhereverItEnds() = runTest {
        val viewModel = newViewModel(newPreferences())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertFalse(viewModel.uiState.value.isSignedIn)

        session.onAuthenticated(TOKEN, PSEUDO)
        assertTrue(viewModel.uiState.value.isSignedIn)

        session.onUnauthorized()
        assertFalse(viewModel.uiState.value.isSignedIn)
    }

    @Test
    fun theWholeAppTakesTheThemeOfThePreferences() = runTest {
        val preferences = newPreferences()
        val viewModel = newViewModel(preferences)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        preferences.themeMode.set(ThemeMode.DARK)
        preferences.appTheme.set(AppTheme.NORD)

        assertEquals(
            AppRootUiState(isSignedIn = false, themeMode = ThemeMode.DARK,
                themeChoice = AppThemeChoice(AppTheme.NORD)),
            viewModel.uiState.value,
        )
    }

    // A notification tapped while signed out waits for the sign-in, then opens and is read once there.
    @Test
    fun aTappedNotificationWaitsForTheNavigationThenIsRead() = runTest {
        val viewModel = newViewModel(newPreferences())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val target = PushTarget(notificationId = 30, novelId = 1, chapterId = 10)

        viewModel.onAction(AppRootAction.OpenNotification(target))
        assertNull(viewModel.uiState.value.pendingTarget)
        assertEquals(emptyList<Long>(), markedRead)

        session.onAuthenticated(TOKEN, PSEUDO)

        val resolved = requireNotNull(viewModel.uiState.value.pendingTarget)
        assertEquals("bell-30", resolved.notice?.id)
        viewModel.onAction(AppRootAction.NotificationOpened(resolved))

        assertNull(viewModel.uiState.value.pendingTarget)
        assertEquals(listOf(30L), markedRead)
    }

    // The new chapters an update of the library found are the app's own notifications, which the server never sent.
    @Test
    fun aNotificationOfTheAppItselfOpensInItsProfileWithoutMarkingAnythingRead() = runTest {
        session.onAuthenticated(TOKEN, PSEUDO, userId = 7L)

        val viewModel = newViewModel(newPreferences())
        val target = PushTarget(notificationId = LOCAL_NOTIFICATION_ID, novelId = 1, chapterId = 10, profile = "7")
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onAction(AppRootAction.OpenNotification(target))

        assertEquals(target, viewModel.uiState.value.pendingTarget)
        assertTrue(markedRead.isEmpty())
    }

    @Test
    fun aNotificationOfAnotherProfileOfThePhoneOpensNothing() = runTest {
        session.onAuthenticated(TOKEN, PSEUDO, userId = 8L)

        val viewModel = newViewModel(newPreferences())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.onAction(AppRootAction.OpenNotification(
            PushTarget(notificationId = LOCAL_NOTIFICATION_ID, novelId = 1, profile = "7")))

        assertNull(viewModel.uiState.value.pendingTarget)
    }

    @Test
    fun aFailedLookupKeepsItsReasonAndLeavesTheNoticeUnread() = runTest {
        session.onAuthenticated(TOKEN, PSEUDO, userId = 7L)

        val viewModel = newViewModel(newPreferences())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val codes = listOf(IOException("offline"), HttpException(Response.error<Unit>(500, "".toResponseBody())))
            .map { failure ->
                notificationApi.onTarget = { throw failure }
                viewModel.onAction(AppRootAction.OpenNotification(PushTarget(notificationId = 30)))

                requireNotNull(viewModel.uiState.value.pendingTarget).also {
                    viewModel.onAction(AppRootAction.NotificationOpened(it))
                }.failure?.code
            }

        assertEquals(listOf(null, 500), codes)
        assertTrue(markedRead.isEmpty())
    }

    // Out of reach, the chapter opens from the phone; a refusal of the server still wins over what the alert knew.
    @Test
    fun aChapterTheAlertNamedOpensWithoutANetworkAndItsNoticeStaysUnread() = runTest {
        session.onAuthenticated(TOKEN, PSEUDO, userId = 7L)

        val viewModel = newViewModel(newPreferences())
        val target = PushTarget.notice("bell-30", 7, chapter = CommunityChapter(CommunityNovel(1), 10, commentId = 5))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val failures = listOf(IOException("offline"), HttpException(Response.error<Unit>(500, "".toResponseBody())),
            HttpException(Response.error<Unit>(404, "".toResponseBody())))

        val resolved = failures.map { failure ->
            notificationApi.onTarget = { throw failure }
            viewModel.onAction(AppRootAction.OpenNotification(target))

            requireNotNull(viewModel.uiState.value.pendingTarget).also {
                viewModel.onAction(AppRootAction.NotificationOpened(it))
            }
        }

        assertEquals(target, resolved[0])
        assertEquals(500, resolved[1].failure?.code)
        assertNull(resolved[2].chapter)
        assertNull(resolved[2].failure)
    }

    @Test
    fun aTapIsDiscardedWhenAnotherAccountSignsIn() = runTest {
        session.onAuthenticated(TOKEN, PSEUDO, userId = 8L)

        val viewModel = newViewModel(newPreferences())
        viewModel.onAction(AppRootAction.OpenNotification(PushTarget(30, recipientId = 7)))

        assertTrue(markedRead.isEmpty())
    }

    private fun openedPushRepository() =
        OpenedPushRepository(notificationRepository(notificationApi), session, CoroutineScope(Dispatchers.Main)) {
            error("Unexpected chat")
        }

    private fun newViewModel(preferences: UiPreferences) = AppRootViewModel(
        sessionStore = session,
        uiPreferences = preferences,
        openedPushRepository = ::openedPushRepository,
    )

    private fun newPreferences() = UiPreferences(InMemoryPreferenceStore())
}
