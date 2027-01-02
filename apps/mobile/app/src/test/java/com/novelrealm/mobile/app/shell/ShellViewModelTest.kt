package com.novelrealm.mobile.app.shell

import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.client.model.UnreadCountResponse
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.core.data.libraryupdate.run.LibraryUpdateRepository
import com.novelrealm.mobile.core.data.messages.MessagingLiveRepository
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.preferences.OwnAvatarStore
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.syncschedule.AppForeground
import com.novelrealm.mobile.core.data.tabbadge.TabBadgeRepository
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val ACCOUNT = 7L
private const val OTHER_ACCOUNT = 8L

class ShellViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val notificationApi = FakeNotificationApi()
    private val notifications = notificationRepository(notificationApi)
    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val avatars = OwnAvatarStore(InMemorySharedPreferences())
    private val libraryPreferences = LibraryPreferences(InMemoryPreferenceStore())
    private val extensionUpdates = MutableSharedFlow<Int>(replay = 1)

    private val viewModel by lazy {
        ShellViewModel(notifications, session, avatars, messaging,
            TabBadgeRepository(LibraryUpdateRepository(libraryPreferences), extensionUpdates), AppForeground())
    }

    private var messageUnread = 0L
    private val messaging by lazy {
        MessagingLiveRepository(object : MessagingStreamApi {
            override suspend fun stream(device: String?) =
                MessagingStreamResponse(null, null, EventKind.REFRESH, null, null)

            override suspend fun unread() = UnreadResponse(0, 0, 0, messageUnread, messageUnread)
        }, emptyFlow(), Json, CoroutineScope(Dispatchers.Main))
    }

    @Test
    fun theBellIsAskedOnTheWayIntoTheForegroundWithoutTheScreenAsking() = runTest {
        notificationApi.onUnreadCount = { UnreadCountResponse(5) }

        assertEquals(5L, viewModel.uiState.value.unreadCount)
    }

    @Test
    fun theForegroundAlsoCountsTheConversationsWithUnreadMessages() = runTest {
        notificationApi.onUnreadCount = { UnreadCountResponse(1) }
        messageUnread = 2

        assertEquals(2L, viewModel.uiState.value.messageUnread)
        assertEquals(1L, viewModel.uiState.value.unreadCount)
    }

    @Test
    fun readingConversationsOutsideTheFeedUpdatesTheEnvelopeWithoutAnotherForegroundEntry() = runTest {
        notificationApi.onUnreadCount = { UnreadCountResponse(3) }
        messageUnread = 2
        assertEquals(2L, viewModel.uiState.value.messageUnread)

        messageUnread = 1
        messaging.unread()
        assertEquals(1L, viewModel.uiState.value.messageUnread)

        messageUnread = 0
        messaging.unread()
        assertEquals(0L, viewModel.uiState.value.messageUnread)
        assertEquals(3L, viewModel.uiState.value.unreadCount)
    }

    @Test
    fun aRemoteRefreshUpdatesTheSharedBadge() = runTest {
        assertEquals(0L, viewModel.uiState.value.unreadCount)
        notificationApi.onUnreadCount = { UnreadCountResponse(2) }

        notifications.refresh()

        assertEquals(2L, viewModel.uiState.value.unreadCount)
    }

    @Test
    fun readingTheDisplayedCommentShowsTheCombinedInboxCount() = runTest {
        notificationApi.onMarkCommentRead = { _, _ -> NotificationReadResponse(marked = 1, unreadCount = 3) }

        notificationApi.onUnreadCount = { UnreadCountResponse(3) }
        notifications.markCommentRead(SourceKind.CHAPTER_COMMENT, 9)

        assertEquals(3L, viewModel.uiState.value.unreadCount)
    }

    @Test
    fun aFailedRefreshKeepsThePreviousCount() = runTest {
        notificationApi.onUnreadCount = { UnreadCountResponse(3) }
        assertEquals(3L, viewModel.uiState.value.unreadCount)

        notificationApi.onUnreadCount = { throw IOException("offline") }
        notifications.refresh()

        assertEquals(3L, viewModel.uiState.value.unreadCount)
    }

    @Test
    fun theAvatarShowsThePictureKeptForTheSignedInAccount() {
        session.onAuthenticated("token", "Lia", ACCOUNT)
        avatars.remember(ACCOUNT, "Liane", "/avatars/7.webp")

        assertEquals(ShellUiState(0L, ACCOUNT, "Liane", "/avatars/7.webp"), viewModel.uiState.value)
    }

    @Test
    fun anAvatarKeptForAnotherAccountLeavesTheInitialsOfTheSession() {
        avatars.remember(OTHER_ACCOUNT, "Noé", "/avatars/8.webp")
        session.onAuthenticated("token", "Lia", ACCOUNT)

        assertEquals(ShellUiState(0L, ACCOUNT, "Lia", null), viewModel.uiState.value)
    }

    @Test
    fun theRecentsBadgeCountsTheNewChaptersNotSeenYet() = runTest {
        assertEquals(0L, viewModel.uiState.value.newUpdates)

        libraryPreferences.newUpdatesCount.set(3)

        assertEquals(3L, viewModel.uiState.value.newUpdates)
    }

    @Test
    fun theRecentsBadgeStaysEmptyWhenTheSettingHidesTheCount() = runTest {
        libraryPreferences.newUpdatesCount.set(3)
        libraryPreferences.newShowUpdatesCount.set(false)

        assertEquals(0L, viewModel.uiState.value.newUpdates)
    }

    @Test
    fun theExtensionsToUpdateCountOnceTheyAreReadAndNothingWaitsForThem() = runTest {
        notificationApi.onUnreadCount = { UnreadCountResponse(5) }

        assertEquals(5L to 0, viewModel.uiState.value.run { unreadCount to extensionUpdates })

        extensionUpdates.emit(2)
        assertEquals(5L to 2, viewModel.uiState.value.run { unreadCount to extensionUpdates })

        extensionUpdates.emit(0)
        assertEquals(0, viewModel.uiState.value.extensionUpdates)
    }
}
