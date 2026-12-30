package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.MessagingStreamApi
import com.novelrealm.client.model.EventKind
import com.novelrealm.client.model.MessagingStreamResponse
import com.novelrealm.client.model.UnreadResponse
import com.novelrealm.mobile.core.data.live.LiveSignal
import com.novelrealm.mobile.core.data.live.ServerSentEvent
import com.novelrealm.mobile.core.network.ApiResult
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.testTimeSource
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

private val UNREAD = UnreadResponse(0, 0, 0, 2, 3)
private const val RECEIPT_EVENT =
    """{"conversationId":7,"expiresAt":null,"kind":"RECEIPT","messageId":9,"typing":null}"""
private const val MESSAGE_EVENT =
    """{"conversationId":7,"expiresAt":null,"kind":"MESSAGE","messageId":10,"typing":null}"""
private const val TYPING_EVENT =
    """{"conversationId":7,"expiresAt":null,"kind":"TYPING","messageId":null,"typing":true}"""

@OptIn(ExperimentalCoroutinesApi::class)
class MessagingLiveRepositoryTest {

    private val api = CountingStreamApi()
    private var connections = 0
    private var openConnections = 0

    @Test
    fun aStreamThatEndsRightAfterOpeningIsOpenedAgainAfterAWaitThatDoubles() = runTest {
        val repository = repository(connection(held = 2.seconds))

        backgroundScope.launch { repository.events.collect {} }
        runCurrent()

        assertEquals(1, connections)
        assertConnectionsAfter(2.seconds + 1.seconds, expected = 2)
        assertConnectionsAfter(2.seconds + 2.seconds, expected = 3)
        assertConnectionsAfter(2.seconds + 4.seconds, expected = 4)
    }

    @Test
    fun aStreamThatHeldIsOpenedAgainAfterOneSecond() = runTest {
        val repository = repository(connection(held = 12.seconds))

        backgroundScope.launch { repository.events.collect {} }
        runCurrent()

        assertConnectionsAfter(12.seconds + 1.seconds, expected = 2)
        assertConnectionsAfter(12.seconds + 1.seconds, expected = 3)
    }

    @Test
    fun theShellTheSessionTheMailboxAndTheThreadShareOneConnection() = runTest {
        val repository = repository(connection(held = Duration.INFINITE))

        val watchers = List(4) { backgroundScope.launch { repository.events.collect {} } }
        runCurrent()

        assertEquals(1, connections)
        assertEquals(1, openConnections)

        watchers.forEach { it.cancel() }
        advanceTimeBy(1.seconds)
        backgroundScope.launch { repository.events.collect {} }
        runCurrent()

        assertEquals(1, connections)
    }

    @Test
    fun theConnectionClosesAFewSecondsAfterTheLastScreenStopsWatching() = runTest {
        val repository = repository(connection(held = Duration.INFINITE))
        val watcher = backgroundScope.launch { repository.events.collect {} }
        runCurrent()

        watcher.cancel()
        advanceTimeBy(5.seconds + 1.milliseconds)

        assertEquals(0, openConnections)
    }

    @Test
    fun everyOpeningAsksTheScreensToRefresh() = runTest {
        val repository = repository(connection(held = 2.seconds))
        val kinds = mutableListOf<EventKind>()

        backgroundScope.launch { repository.events.collect { kinds += it.kind } }
        advanceTimeBy(3.seconds + 1.milliseconds)

        assertEquals(listOf(EventKind.REFRESH, EventKind.REFRESH), kinds)
    }

    @Test
    fun theChangesOfABurstArriveTogetherWithoutThoseWhoType() = runTest {
        val repository = repository(flow {
            for (event in listOf(RECEIPT_EVENT, TYPING_EVENT, MESSAGE_EVENT)) {
                emit(LiveSignal.Received(ServerSentEvent("messaging", event)))
            }

            delay(1.seconds)
            emit(LiveSignal.Received(ServerSentEvent("messaging", MESSAGE_EVENT)))

            awaitCancellation()
        })

        val bursts = mutableListOf<List<EventKind>>()

        backgroundScope.launch { repository.bursts().collect { burst -> bursts += burst.map { it.kind } } }
        advanceTimeBy(2.seconds)

        assertEquals(listOf(listOf(EventKind.RECEIPT, EventKind.MESSAGE), listOf(EventKind.MESSAGE)), bursts)
    }

    @Test
    fun aLateReactionAnswerJoinsItsLiveEventAndAnAnswerAloneRefreshesOnlyTheConversation() = runTest {
        val change = MessagingStreamResponse(7, null, EventKind.UPDATED, 10, null)
        val repository = repository(flow {
            emit(LiveSignal.Received(ServerSentEvent("messaging", Json.encodeToString(change))))
            awaitCancellation()
        })

        val answers = flow {
            delay(100.milliseconds)
            emit(change)
            delay(1.seconds)
            emit(change)
        }

        val conversation = mutableListOf<Set<MessagingStreamResponse>>()
        val mailbox = mutableListOf<Set<MessagingStreamResponse>>()

        backgroundScope.launch { repository.bursts(answers).collect { conversation += it } }
        backgroundScope.launch { repository.bursts().collect { mailbox += it } }
        advanceTimeBy(500.milliseconds)
        assertEquals(listOf(setOf(change)), conversation)

        repository.networkChanged(false)
        advanceTimeBy(1.seconds)

        assertEquals(listOf(setOf(change), setOf(change)), conversation)
        assertEquals(listOf(setOf(change)), mailbox)
    }

    @Test
    fun screensAskingForTheUnreadCountsTogetherShareOneRequest() = runTest {
        val repository = repository(connection(held = Duration.INFINITE))
        api.answer = CompletableDeferred()

        val answers = List(3) { async { repository.unread() } }
        runCurrent()
        api.answer.complete(UNREAD)

        assertEquals(List(3) { ApiResult.Success(UNREAD) }, answers.awaitAll())
        assertEquals(1, api.unreadCalls)
    }

    @Test
    fun aRequestForTheUnreadCountsAfterTheLastAnswerIsSentAgain() = runTest {
        val repository = repository(connection(held = Duration.INFINITE))
        api.answer = CompletableDeferred(UNREAD)

        repository.unread()
        repository.unread()

        assertEquals(2, api.unreadCalls)
    }

    @Test
    fun aSignOutClosesTheStreamAtOnceAndTheNextSignInOpensANewOne() = runTest {
        val signedIn = MutableStateFlow(true)
        val repository = MessagingLiveRepository(api, connection(held = Duration.INFINITE), Json, backgroundScope,
            testTimeSource, signedIn)
        backgroundScope.launch { repository.events.collect {} }
        runCurrent()

        signedIn.value = false
        runCurrent()

        val afterSignOut = openConnections
        signedIn.value = true
        runCurrent()

        assertEquals(0, afterSignOut)
        assertEquals(2, connections)
        assertEquals(1, openConnections)
    }

    @Test
    fun aFailedRefreshKeepsTheBadgeAndSignOutClearsItEvenWithARequestInFlight() = runTest {
        val repository = repository(connection(held = Duration.INFINITE))
        api.answer = CompletableDeferred(UNREAD)
        repository.unread()

        api.answer = CompletableDeferred<UnreadResponse>().also { it.completeExceptionally(IOException("offline")) }
        repository.unread()
        assertEquals(2L, repository.unreadConversations.value)

        api.answer = CompletableDeferred()

        val oldSession = async { repository.unread() }
        runCurrent()
        repository.onSessionEnded()
        assertEquals(0L, repository.unreadConversations.value)

        api.answer.complete(UNREAD)
        oldSession.await()
        assertEquals(0L, repository.unreadConversations.value)
    }

    @Test
    fun aRequestForTheUnreadCountsAfterAnEventIsNotAnsweredByOneSentBeforeIt() = runTest {
        val repository = repository(flow {
            emit(LiveSignal.Opened)
            delay(1.seconds)
            emit(LiveSignal.Received(ServerSentEvent("messaging", RECEIPT_EVENT)))
            awaitCancellation()
        })

        val delayed = api.answer
        backgroundScope.launch { repository.events.collect {} }
        runCurrent()

        val before = async { repository.unread() }
        advanceTimeBy(1.seconds + 1.milliseconds)

        val read = UNREAD.copy(unreadConversationCount = 0, unreadCount = 0)
        api.answer = CompletableDeferred(read)
        assertEquals(ApiResult.Success(read), repository.unread())

        delayed.complete(UNREAD)
        assertEquals(ApiResult.Success(UNREAD), before.await())
        assertEquals(2, api.unreadCalls)
        assertEquals(0L, repository.unreadConversations.value)
    }

    private fun TestScope.repository(connection: Flow<LiveSignal>) =
        MessagingLiveRepository(api, connection, Json, backgroundScope, testTimeSource)

    private fun connection(held: Duration) = flow {
        connections++
        openConnections++

        try {
            emit(LiveSignal.Opened)

            if (held.isInfinite()) awaitCancellation() else delay(held)
        } finally {
            openConnections--
        }
    }

    private fun TestScope.assertConnectionsAfter(wait: Duration, expected: Int) {
        advanceTimeBy(wait - 1.milliseconds)
        assertEquals(expected - 1, connections)

        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertEquals(expected, connections)
    }
}

private class CountingStreamApi : MessagingStreamApi {
    var answer = CompletableDeferred<UnreadResponse>()
    var unreadCalls = 0

    override suspend fun stream(device: String?) = MessagingStreamResponse(null, null, EventKind.REFRESH, null, null)

    override suspend fun unread(): UnreadResponse {
        unreadCalls++

        return answer.await()
    }
}
