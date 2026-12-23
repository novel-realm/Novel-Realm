package com.novelrealm.mobile.feature.inbox.overview

import com.novelrealm.client.api.MemberFollowApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.MemberSuggestionApi
import com.novelrealm.client.api.SocialInboxApi
import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.RelationshipRepository
import com.novelrealm.mobile.core.data.inbox.InboxRepository
import com.novelrealm.mobile.core.data.inbox.InboxUnreadRepository
import com.novelrealm.mobile.core.data.notification.FakeNotificationApi
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.notification.OpenedPushRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val ACCOUNT = 7L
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
    private var listing: suspend () -> Unit = {}
    private var page: suspend (Boolean, String?) -> SocialInboxResponse = { unread, cursor ->
        val answer = if (cursor == null) FIRST else NEXT
        val rows = answer.items.map { it.copy(read = it.id in read) }.filter { !unread || !it.read }
        answer.copy(items = rows, unreadCount = FIRST.unreadCount - read.size)
    }

    private val api = FakeNotificationApi().apply {
        onInbox = { unread, cursor, limit ->
            if (limit > 1) {
                requests += unread to cursor
                listing()
            }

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

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        .apply { onAuthenticated("token", "Reader", ACCOUNT) }
    private val opened = OpenedPushRepository(notifications, session, CoroutineScope(Dispatchers.Main)) {
        error("Unexpected chat")
    }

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
    fun aTappedRowShowsReadBeforeTheServerFindsItsPage() = runTest {
        val target = CompletableDeferred<SocialNoticeResponse>()
        api.onTarget = { target.await() }

        val model = viewModel()
        model.onAction(InboxAction.ShowUnreadOnly(true))
        launch { opened.open(FOLLOW.id, setOf(FOLLOW.id), ACCOUNT) }
        runCurrent()

        assertEquals(listOf(false, true), model.uiState.value.visibleNotifications.map { it.read })
        assertEquals(2L, model.uiState.value.visibleCount)
        assertTrue(writes.isEmpty())

        target.complete(FOLLOW)
        runCurrent()

        assertEquals(listOf(FOLLOW.id), writes)
        assertEquals(listOf(REPLY), model.uiState.value.visibleNotifications)
        assertEquals(2L, model.uiState.value.visibleCount)
    }

    @Test
    fun aTappedRowStaysReadWhileTheListIsReadAgain() = runTest {
        val model = viewModel()
        val reading = CompletableDeferred<Unit>()
        listing = { reading.await() }

        opened.open(FOLLOW.id, emptySet(), ACCOUNT)
        runCurrent()

        assertTrue(notifications.tapped.keys.value.isEmpty())
        assertTrue(model.uiState.value.visibleNotifications.last().read)

        reading.complete(Unit)
        runCurrent()

        assertTrue(model.uiState.value.opening.isEmpty())
        assertTrue(model.uiState.value.visibleNotifications.last().read)
    }

    @Test
    fun aRowWhosePageCannotBeFoundTurnsUnreadAgain() = runTest {
        api.onTarget = { throw IOException("offline") }

        val model = viewModel()
        opened.open(FOLLOW.id, emptySet(), ACCOUNT)
        runCurrent()

        assertEquals(FIRST.items, model.uiState.value.visibleNotifications)
        assertEquals(3L, model.uiState.value.visibleCount)
        assertTrue(writes.isEmpty())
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
    fun swipingAGroupIsOneWriteForAllItsLinesBothWays() = runTest {
        val groups = mutableListOf<List<String>>()
        val grouping = object : SocialInboxApi by api {
            override suspend fun readGroup(keys: List<String>) = api.readGroup(keys).also { groups += keys }

            override suspend fun unreadGroup(keys: List<String>) = api.unreadGroup(keys).also { groups += keys }
        }

        val receipts = InboxUnreadRepository(grouping)
        val model = InboxViewModel(InboxRepository(receipts, NotificationRepository(api, receipts)), relationships)
        val ids = setOf(REPLY.id, FOLLOW.id)

        model.onAction(InboxAction.ChangeRead(ids, true))
        assertEquals(1L, model.uiState.value.visibleCount)
        model.onAction(InboxAction.ChangeRead(ids, false))

        assertEquals(listOf(ids.toList(), ids.toList()), groups)
        assertEquals(3L, model.uiState.value.visibleCount)
    }

    @Test
    fun onlyTheMemberTurnsTheWheelOfTheList() = runTest {
        val model = viewModel()
        val answer = CompletableDeferred<Unit>()
        listing = { answer.await() }

        backgroundScope.launch { notifications.refresh() }
        runCurrent()
        assertTrue(model.uiState.value.isLoading)
        assertFalse(model.uiState.value.isPulling)

        model.onAction(InboxAction.Retry)
        assertTrue(model.uiState.value.isPulling)
        answer.complete(Unit)
        runCurrent()
        assertFalse(model.uiState.value.isPulling)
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
        model.onAction(InboxAction.ChangeRead(setOf(REPLY.id), true))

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
        opened.open(REPLY.id, setOf(REPLY.id, FOLLOW.id), ACCOUNT)

        assertEquals(listOf(REPLY.id, FOLLOW.id), writes)
        assertTrue(model.uiState.value.visibleNotifications.all { it.read })
    }

    @Test
    fun acceptingARequestTwiceAnswersItOnceAndDropsItsRow() = runTest {
        val late = CompletableDeferred<Unit>()
        answer = { late.await() }
        page = { _, _ -> SocialInboxResponse(listOf(REPLY, REQUEST), null, 2) }

        val model = viewModel()
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = true))
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = true))
        assertEquals(setOf(REQUEST.id), model.uiState.value.answering)
        late.complete(Unit)

        assertEquals(listOf(14L to true), answers)
        assertEquals(listOf(REPLY), model.uiState.value.notifications)
        assertTrue(model.uiState.value.answering.isEmpty())
    }

    @Test
    fun aRefusedRequestLeavesAtOnceAndUndoPutsItBackBeforeTheServerHears() = runTest {
        page = { _, _ -> SocialInboxResponse(listOf(REPLY, REQUEST), null, 2) }

        val model = viewModel()
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = false))
        assertEquals(listOf(REPLY), model.uiState.value.visibleNotifications)
        assertEquals(1L, model.uiState.value.visibleCount)

        val notice = model.uiState.value.shownNotices.single()
        assertEquals(UiText.Resource(R.string.common_request_refused_message), notice.message)

        model.onAction(InboxAction.NoticeHandled(notice.id, undo = true))

        assertEquals(listOf(REPLY, REQUEST), model.uiState.value.visibleNotifications)
        assertEquals(2L, model.uiState.value.visibleCount)
        assertTrue(answers.isEmpty())
    }

    @Test
    fun aRefusalReachesTheServerOnceItsNoticeEnds() = runTest {
        page = { _, _ -> SocialInboxResponse(listOf(REPLY, REQUEST), null, 2) }

        val model = viewModel()
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = false))
        assertTrue(answers.isEmpty())
        model.onAction(InboxAction.NoticeHandled(model.uiState.value.shownNotices.single().id, undo = false))

        assertEquals(listOf(14L to false), answers)
        assertEquals(listOf(REPLY), model.uiState.value.notifications)
        assertEquals(1L, model.uiState.value.visibleCount)
        assertTrue(model.uiState.value.shownNotices.isEmpty())
    }

    @Test
    fun aFailedRefusalPutsTheRequestBackAndSaysWhy() = runTest {
        answer = { throw IOException("offline") }
        page = { _, _ -> SocialInboxResponse(listOf(REQUEST), null, 1) }

        val model = viewModel()
        model.onAction(InboxAction.AnswerRequest(REQUEST, accept = false))
        model.onAction(InboxAction.NoticeHandled(model.uiState.value.shownNotices.single().id, undo = false))

        assertEquals(listOf(REQUEST), model.uiState.value.visibleNotifications)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message),
            model.uiState.value.shownNotices.single().message)
    }

    @Test
    fun aRequestAnsweredInTheListOfRequestsLeavesTheInbox() = runTest {
        page = { _, _ -> SocialInboxResponse(listOf(REPLY, REQUEST), null, 2) }

        val model = viewModel()
        relationships.change(REQUEST.actorId ?: 0, MemberCommand.Refuse)

        assertEquals(listOf(REPLY), model.uiState.value.visibleNotifications)
        assertEquals(1L, model.uiState.value.visibleCount)
    }
}
