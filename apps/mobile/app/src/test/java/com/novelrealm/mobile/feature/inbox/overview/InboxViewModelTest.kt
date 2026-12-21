package com.novelrealm.mobile.feature.inbox.overview

import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.inbox.InboxRepository
import com.novelrealm.mobile.core.data.inbox.InboxUnreadRepository
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private val REPLY = inboxNotice("bell-1")
private val FOLLOW = inboxNotice("social-1", "NEW_FOLLOWER")
private val REQUEST = inboxNotice("social-2", "FOLLOW_REQUEST")
private val FIRST = SocialInboxResponse(listOf(REPLY, FOLLOW), "next-opaque", 3)
private val NEXT = SocialInboxResponse(listOf(FOLLOW, REQUEST), null, 3)

class InboxViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()
    private val read = mutableSetOf<String>()
    private val writes = mutableListOf<String?>()
    private val requests = mutableListOf<Pair<Boolean, String?>>()
    private var save: suspend () -> Unit = {}
    private var page: suspend (Boolean, String?) -> SocialInboxResponse = { unread, cursor ->
        val answer = if (cursor == null) FIRST else NEXT
        val rows = answer.items.map { it.copy(read = it.id in read) }.filter { !unread || !it.read }
        answer.copy(items = rows, unreadCount = FIRST.unreadCount - read.size)
    }

    private val api = FakeNotificationApi().apply {
        onInbox = { unread, cursor, limit ->
            if (limit > 1) requests += unread to cursor
            page(unread, cursor)
        }

        onSocialUnread = { read.remove(it) }
        onSocialRead = { id ->
            writes += id
            save()
            read += id
        }

        onMarkAllRead = {
            writes += null
            save()
            read += listOf(REPLY.id, FOLLOW.id, REQUEST.id)
        }
    }

    private val answers = mutableListOf<Pair<Long, Boolean>>()
    private var answer: suspend () -> Unit = {}
    private val follows = object : MemberFollowApi by unusedApi() {
        override suspend fun accept(memberId: Long) {
            answers += memberId to true
            answer()
        }

        override suspend fun refuse(memberId: Long) {
            answers += memberId to false
            answer()
        }
    }

    private val receipts = InboxUnreadRepository(api)
    private val notifications = NotificationRepository(api, receipts)
    private val inbox = InboxRepository(receipts, notifications)
    private val relationships = RelationshipRepository(follows, unusedApi<MemberSafetyApi>(),
        unusedApi<MemberSuggestionApi>())

    private fun viewModel() = InboxViewModel(inbox, relationships)

    @Test
    fun theFirstPageCountsBothSourcesAndKeepsTheirOpaqueIds() = runTest {
        val state = viewModel().uiState.value

        assertEquals(listOf(REPLY, FOLLOW), state.notifications)
        assertEquals(3L, state.visibleCount)
        assertEquals(FIRST.nextCursor, state.nextCursor)
    }

    @Test
    fun pagingFollowsTheCursorAndDropsDuplicateRows() = runTest {
        val model = viewModel()
        model.onAction(InboxAction.LoadMore)
        model.onAction(InboxAction.LoadMore)

        assertEquals(listOf(REPLY, FOLLOW, REQUEST), model.uiState.value.notifications)
        assertEquals(listOf(false to null, false to "next-opaque"), requests)
        assertNull(model.uiState.value.nextCursor)
    }

    @Test
    fun aReadOnAnotherSurfaceRefreshesThePreviouslyLoadedRange() = runTest {
        val model = viewModel()
        model.onAction(InboxAction.LoadMore)
        page = { _, cursor -> if (cursor == null) FIRST.copy(items = listOf(REPLY.copy(read = true)))
            else NEXT.copy(unreadCount = 2) }
        notifications.refresh()

        assertTrue(model.uiState.value.notifications.first().read)
        assertEquals(2L, model.uiState.value.unreadCount)
        assertEquals(4, requests.size)
    }

    @Test
    fun switchingFiltersDiscardsAnOlderAnswerAndStartsAtTheFirstCursor() = runTest {
        val late = CompletableDeferred<SocialInboxResponse>()
        page = { unread, _ -> if (unread) late.await() else FIRST }

        val model = viewModel()
        model.onAction(InboxAction.ShowUnreadOnly(true))
        assertTrue(model.uiState.value.isLoading)
        model.onAction(InboxAction.ShowUnreadOnly(false))
        late.complete(NEXT)

        assertFalse(model.uiState.value.unreadOnly)
        assertEquals(FIRST.items, model.uiState.value.notifications)
        assertEquals(listOf(false to null, true to null, false to null), requests)
    }

    @Test
    fun openingASocialRowMarksOnlyItsOpaqueIdBeforeTheWriteReturns() = runTest {
        val answer = CompletableDeferred<Unit>()
        save = { answer.await() }

        val model = viewModel()
        model.onAction(InboxAction.Open(FOLLOW, setOf(FOLLOW.id)))
        model.onAction(InboxAction.Open(FOLLOW, setOf(FOLLOW.id)))

        assertTrue(model.uiState.value.visibleNotifications.last().read)
        assertFalse(model.uiState.value.visibleNotifications.first().read)
        assertEquals(listOf(FOLLOW.id), writes)
        answer.complete(Unit)
        assertEquals(2L, model.uiState.value.unreadCount)
    }

    @Test
    fun swipingReadHidesTheRowImmediatelyInUnreadAndTheInverseRestoresItInAll() = runTest {
        val model = viewModel()
        model.onAction(InboxAction.ChangeRead(setOf(REPLY.id), true))
        assertEquals(listOf(REPLY.id), writes)
        model.onAction(InboxAction.ChangeRead(setOf(REPLY.id), false))

        assertFalse(REPLY.id in read)
        assertEquals(FIRST.items, model.uiState.value.visibleNotifications)
        assertEquals(3L, model.uiState.value.visibleCount)
        model.onAction(InboxAction.ShowUnreadOnly(true))
        model.onAction(InboxAction.ChangeRead(setOf(REPLY.id), true))
        assertEquals(listOf(FOLLOW), model.uiState.value.visibleNotifications)
    }

    @Test
    fun theGlobalActionAcknowledgesAllAndSelectionCanRestoreOnlyItsRows() = runTest {
        val model = viewModel()
        model.onAction(InboxAction.MarkAllRead)
        model.onAction(InboxAction.MarkAllRead)

        assertEquals(listOf<String?>(null), writes)
        assertEquals(0L, model.uiState.value.visibleCount)
        model.onAction(InboxAction.ChangeRead(setOf(FOLLOW.id), false))
        assertEquals(1L, model.uiState.value.visibleCount)
        assertTrue(model.uiState.value.visibleNotifications.first().read)
        assertFalse(model.uiState.value.visibleNotifications.last().read)
    }

    @Test
    fun aFailedWriteRestoresTheRowAndTheCounter() = runTest {
        save = { throw IOException("offline") }

        val model = viewModel()
        model.onAction(InboxAction.ShowUnreadOnly(true))
        model.onAction(InboxAction.Open(REPLY, setOf(REPLY.id)))

        assertEquals(FIRST.items, model.uiState.value.visibleNotifications)
        assertEquals(3L, model.uiState.value.visibleCount)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message),
            model.uiState.value.notices.single().message)
    }

    @Test
    fun aFailedRefreshKeepsTheContentAndExposesOfflineRetry() = runTest {
        val model = viewModel()
        page = { _, _ -> throw IOException("offline") }
        model.onAction(InboxAction.Retry)

        assertEquals(FIRST.items, model.uiState.value.visibleNotifications)
        assertTrue(model.uiState.value.offline)
        assertFalse(model.uiState.value.isLoading)
    }

    @Test
    fun openingAGroupMarksEveryNoticeItHolds() = runTest {
        val model = viewModel()
        model.onAction(InboxAction.Open(REPLY, setOf(REPLY.id, FOLLOW.id)))

        assertEquals(listOf(REPLY.id, FOLLOW.id), writes)
        assertTrue(model.uiState.value.visibleNotifications.all { it.read })
    }

    @Test
    fun answeringARequestOnceDropsItsRowAndReloadsTheInbox() = runTest {
        val late = CompletableDeferred<Unit>()
        answer = { late.await() }
        page = { _, _ -> SocialInboxResponse(listOf(REPLY, REQUEST), null, 2) }

        val model = viewModel()
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = true))
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = true))
        assertEquals(setOf(REQUEST.id), model.uiState.value.answering)
        page = { _, _ -> SocialInboxResponse(listOf(REPLY), null, 1) }
        late.complete(Unit)

        assertEquals(listOf(14L to true), answers)
        assertEquals(listOf(REPLY), model.uiState.value.notifications)
        assertTrue(model.uiState.value.answering.isEmpty())
    }

    @Test
    fun aFailedRefusalKeepsTheRequestAndSaysWhy() = runTest {
        answer = { throw IOException("offline") }
        page = { _, _ -> SocialInboxResponse(listOf(REQUEST), null, 1) }

        val model = viewModel()
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = false))

        assertEquals(listOf(REQUEST), model.uiState.value.notifications)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message),
            model.uiState.value.notices.single().message)
    }
}
