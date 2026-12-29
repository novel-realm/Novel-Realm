package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.model.NotificationReadResponse
import com.novelrealm.client.model.NotificationType
import com.novelrealm.client.model.PageResponseNotificationResponse
import com.novelrealm.client.model.SocialInboxResponse
import com.novelrealm.client.model.SourceKind
import com.novelrealm.client.model.UnreadCountResponse
import com.novelrealm.mobile.core.data.inbox.InboxUnreadRepository
import com.novelrealm.mobile.core.network.ApiResult
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val SERVER_PAGE = """
    {"content":[{"id":5,"seq":12,"type":"MENTION","actorId":2,"actorPseudo":"Bob","actorAvatarUrl":null,"novelId":1,
    "novelTitle":"Roman","novelCoverUrl":null,"chapterId":10,"chapterNumber":3,"chapterTitle":"Trois",
    "commentKind":"PASSAGE_COMMENT","commentId":8,"blockIndex":4,"excerpt":"Salut","read":false,
    "createdAt":"2026-12-01T10:00:00Z","eventCount":1,"novelRef":null,"chapterRef":null}],"page":0,"size":20,
    "totalElements":1,"totalPages":1}
""".trimIndent()

// The settings of the Json of the app (di/AppContainer).
private val JSON = Json {
    ignoreUnknownKeys = true
    isLenient = true
}

private val SECOND = TimeUnit.SECONDS.toNanos(1)

class NotificationRepositoryTest {
    private var clock = 0L
    private var countRequests = 0
    private var commentReads = 0
    private val api = FakeNotificationApi().apply {
        onUnreadCount = {
            countRequests++
            UnreadCountResponse(countRequests.toLong())
        }

        onMarkCommentRead = { _, _ ->
            commentReads++
            NotificationReadResponse(marked = 1, unreadCount = 0)
        }
    }

    private fun clocked() = NotificationRepository(api,
        InboxUnreadRepository(api)) { clock }

    @Test
    fun checksOfTheBellWithinFiveSecondsShareOneCount() = runTest {
        val repository = clocked()

        repository.unreadCount()
        clock += 4 * SECOND
        repository.unreadCount()

        assertEquals(1, countRequests)
        clock += 2 * SECOND
        assertEquals(ApiResult.Success(2L), repository.unreadCount())
        assertEquals(2L, repository.unread.value)
    }

    @Test
    fun checksThatQueueBehindACountInFlightShareIt() = runTest {
        val answer = CompletableDeferred<UnreadCountResponse>()
        api.onUnreadCount = {
            countRequests++
            answer.await()
        }

        val repository = clocked()

        val checks = List(3) { launch(start = CoroutineStart.UNDISPATCHED) { repository.unreadCount() } }
        answer.complete(UnreadCountResponse(4))
        checks.joinAll()

        assertEquals(1, countRequests)
        assertEquals(4L, repository.unread.value)
    }

    @Test
    fun aRefreshAsksTheServerEvenRightAfterACheck() = runTest {
        val repository = clocked()

        repository.unreadCount()
        clock += 1
        repository.refresh()

        assertEquals(2, countRequests)
        assertEquals(2L, repository.unread.value)
    }

    @Test
    fun aFailedCountLeavesTheNextCheckFreeToAskAgain() = runTest {
        api.onUnreadCount = {
            countRequests++

            if (countRequests == 1) throw IOException("offline") else UnreadCountResponse(3)
        }

        val repository = clocked()

        repository.unreadCount()
        clock += 1
        repository.unreadCount()

        assertEquals(2, countRequests)
        assertEquals(3L, repository.unread.value)
    }

    @Test
    fun aCommentSeenAgainIsNotMarkedReadAgainUntilARefresh() = runTest {
        val repository = clocked()

        repeat(3) { repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4) }
        repository.markCommentRead(SourceKind.PASSAGE_COMMENT, 4)

        assertEquals(2, commentReads)
        repository.refresh()
        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)
        assertEquals(3, commentReads)
    }

    @Test
    fun aCommentWhoseReadFailedIsSentAgain() = runTest {
        api.onMarkCommentRead = { _, _ ->
            commentReads++

            if (commentReads == 1) throw IOException("offline") else NotificationReadResponse(1, 0)
        }

        val repository = clocked()

        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)

        val second = repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)

        assertEquals(2, commentReads)
        assertEquals(ApiResult.Success(NotificationReadResponse(1, 1)), second)
    }

    @Test
    fun aCountThatGrowsLetsTheCommentsSeenBeMarkedAgain() = runTest {
        val repository = clocked()

        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)
        repository.unreadCount()
        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)

        assertEquals(2, commentReads)
    }

    @Test
    fun signingOutForgetsTheCommentsReadAndTheLastCount() = runTest {
        api.onMarkCommentRead = { _, _ ->
            commentReads++
            NotificationReadResponse(marked = 0, unreadCount = 0)
        }

        val repository = clocked()

        repository.unreadCount()
        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)
        repository.onSessionEnded()
        repository.unreadCount()
        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)

        assertEquals(2, countRequests)
        assertEquals(2, commentReads)
    }

    @Test
    fun aRemoteRefreshPreservesTheLocalReadThatMustReconcileTheShade() = runTest {
        val api = FakeNotificationApi().apply { onMarkCommentRead = { _, _ -> NotificationReadResponse(1, 0) } }
        val repository = notificationRepository(api)

        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 7)
        repository.refresh()

        assertEquals(1L, repository.localReads.value)
        assertEquals(2L, repository.changes.value)
    }

    @Test
    fun aCountThatArrivesAfterSignOutCannotRestoreThePreviousBadge() = runTest {
        val answer = CompletableDeferred<UnreadCountResponse>()
        val repository = notificationRepository(FakeNotificationApi().apply { onUnreadCount = { answer.await() } })
        val loading = launch(start = CoroutineStart.UNDISPATCHED) { repository.unreadCount() }

        repository.onSessionEnded()
        answer.complete(UnreadCountResponse(5))
        loading.join()

        assertEquals(0L, repository.unread.value)
    }

    @Test
    fun manualUnreadAllowsTheSameCommentToBeReadAgainAndRequestsOneReconciliation() = runTest {
        val repository = clocked()
        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)

        val before = repository.localReads.value

        repository.mark(listOf("bell-7"), read = false)

        assertEquals(before + 1, repository.localReads.value)

        repository.markCommentRead(SourceKind.CHAPTER_COMMENT, 4)

        assertEquals(2, commentReads)
    }

    @Test
    fun directTargetReadsRefreshTheSharedInboxCount() = runTest {
        val notifications = clocked()
        notifications.readTarget("POST", 30)

        assertEquals(1L, notifications.unread.value)
        assertEquals(1L, notifications.localReads.value)
    }

    @Test
    fun theEchoOfAReadOfThisPhoneAsksForNothingAndAChangeMadeElsewhereReadsTheLinesAgain() = runTest {
        val repository = clocked()
        repository.mark(listOf("bell-1", "bell-2"), read = true)

        val shown = repository.changes.value

        assertFalse(repository.heard(repository.unread.value))
        assertEquals(shown, repository.changes.value)

        assertTrue(repository.heard(5))
        assertEquals(5L, repository.unread.value)
        assertEquals(shown + 1, repository.changes.value)
        assertEquals(1, countRequests)
    }

    @Test
    fun aHeartTakenBackRightAfterAReadOfThisPhoneReadsTheLinesAgain() = runTest {
        val repository = clocked()
        repository.mark(listOf("bell-1"), read = true)

        val count = repository.unread.value
        assertFalse(repository.heard(count))

        val shown = repository.changes.value
        assertTrue(repository.heard(count))
        assertEquals(shown + 1, repository.changes.value)
    }

    @Test
    fun theStreamThenThePushOfOneReadOfThisPhoneAskForNothing() = runTest {
        api.onInbox = { _, _, _ -> SocialInboxResponse(emptyList(), null, unreadCount = 4) }

        val repository = clocked()
        repository.mark(listOf("bell-1"), read = true)

        val shown = repository.changes.value
        assertFalse(repository.heard(repository.unread.value))
        assertFalse(repository.heard())
        assertEquals(shown, repository.changes.value)
    }

    @Test
    fun aPageOpenedWithNothingToReadUnderItLeavesTheNextChangeHeard() = runTest {
        api.onInbox = { _, _, _ -> SocialInboxResponse(emptyList(), null, unreadCount = 4) }

        val repository = clocked()
        repository.unreadCount()
        repository.readTarget("POST", 22)

        val shown = repository.changes.value
        assertTrue(repository.heard(4))
        assertEquals(shown + 1, repository.changes.value)
    }

    @Test
    fun aSameCountLongAfterTheLastReadStillReadsTheLinesAgain() = runTest {
        val repository = clocked()
        repository.mark(listOf("bell-1"), read = true)
        clock += 6 * SECOND

        assertTrue(repository.heard(repository.unread.value))
    }

    @Test
    fun thePushOfAReadMadeHereAsksTheCountAloneAndOneMadeElsewhereReadsTheLinesAgain() = runTest {
        var unread = 4L
        api.onInbox = { _, _, _ -> SocialInboxResponse(emptyList(), null, unread) }

        val repository = clocked()
        repository.mark(listOf("bell-1"), read = true)

        val shown = repository.changes.value

        assertFalse(repository.heard())
        assertEquals(shown, repository.changes.value)

        unread = 3
        assertTrue(repository.heard())
        assertEquals(3L, repository.unread.value)
        assertEquals(shown + 1, repository.changes.value)
    }

    @Test
    fun aPushWhoseCountCannotBeAskedStillReadsTheLinesAgain() = runTest {
        api.onInbox = { _, _, _ -> throw IOException("offline") }

        val repository = clocked()
        val shown = repository.changes.value

        assertFalse(repository.heard())
        assertEquals(shown + 1, repository.changes.value)
    }

    @Test
    fun theCatchUpAsksTheUnreadAfterItsSeqAPageAtATime() = runTest {
        val queries = mutableListOf<NotificationQuery>()
        val notificationApi = FakeNotificationApi().apply {
            onQuery = { query ->
                queries += query
                notificationPage(listOf(notification(id = 13)))
            }
        }

        val result = notificationRepository(notificationApi).unreadAfter(12)

        val expected = NotificationQuery(unreadOnly = true, after = 12, page = 0, size = CATCH_UP_PAGE_SIZE)

        assertEquals(listOf(expected), queries)
        assertEquals(listOf("bell-13"), (result as ApiResult.Success).data.map { it.id })
    }

    @Test
    fun theNewestNotificationsAreOnePageOfTheInboxUnderItsFilter() = runTest {
        val notificationApi = FakeNotificationApi()
        val row = with(notificationApi) { notification(id = 40).copy(seq = 41).notice() }
        val asked = mutableListOf<Pair<Boolean, Int>>()
        notificationApi.onInbox = { unreadOnly, _, limit ->
            asked += unreadOnly to limit
            com.novelrealm.client.model.SocialInboxResponse(listOf(row), null, 0)
        }

        val repository = notificationRepository(notificationApi)

        assertEquals(ApiResult.Success(listOf(row)), repository.newest(count = 1))
        assertEquals(ApiResult.Success(listOf(row)), repository.newest(count = 50, unreadOnly = true))
        assertEquals(listOf(false to 1, true to 50), asked)
    }

    // The generated model marks its enums contextual; with no serializer registered, the enum's own one must decode.
    @Test
    fun theEnumsOfANotificationDecodeFromTheJsonOfTheServer() {
        val notification = JSON.decodeFromString<PageResponseNotificationResponse>(SERVER_PAGE).content.single()

        assertEquals(NotificationType.MENTION, notification.type)
        assertEquals(SourceKind.PASSAGE_COMMENT, notification.commentKind)
    }

    // An installed app keeps its inbox when a newer server sends a type it does not know yet.
    @Test
    fun aTypeANewerServerAddsDecodesAsUnknownInsteadOfFailingThePage() {
        val page = SERVER_PAGE.replace("\"MENTION\"", "\"BADGE_EARNED\"")

        val notification = JSON.decodeFromString<PageResponseNotificationResponse>(page).content.single()

        assertEquals(NotificationType.UNKNOWN_DEFAULT_OPEN_API, notification.type)
    }
}
