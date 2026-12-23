package com.novelrealm.mobile.core.data.live

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

private const val FIRST_CHAPTER = 7L
private const val SECOND_CHAPTER = 8L
private const val NOT_FOUND = 404
private const val CONFLICT = 409

@OptIn(ExperimentalCoroutinesApi::class)
class FollowedChapterLiveApiTest {

    private val tap = LiveStreamTap()
    private val signals = MutableSharedFlow<LiveSignal>()
    private val followed = mutableListOf<Long>()
    private val unfollowed = mutableListOf<Long>()
    private var connections = 0
    private var followAnswer: ApiResult<Unit> = ApiResult.Success(Unit)

    @Test
    fun onlyNotificationEventsAndReconnectionsRefreshTheBell() = runTest {
        val bells = mutableListOf<BellChange?>()

        backgroundScope.launch { tap.bellChanges.collect { bells += it } }
        backgroundScope.launch { tap.watch(signals).collect {} }
        runCurrent()
        signals.emit(LiveSignal.Opened)
        runCurrent()
        signals.emit(discussion(FIRST_CHAPTER))
        signals.emit(LiveSignal.Received(ServerSentEvent("messaging", "{}")))
        signals.emit(LiveSignal.Received(ServerSentEvent("notification", """{"seq":9,"unreadCount":2}""")))
        runCurrent()
        signals.emit(LiveSignal.Opened)
        runCurrent()

        assertEquals(listOf(null, BellChange(seq = 9, unreadCount = 2), null), bells)
    }

    @Test
    fun twoChaptersRideOnTheOneStreamOfTheAppEachWithItsOwnEvents() = runTest {
        val api = api()
        val first = mutableListOf<LiveSignal>()
        val second = mutableListOf<LiveSignal>()

        backgroundScope.launch { api.connect(FIRST_CHAPTER).collect { first += it } }
        backgroundScope.launch { api.connect(SECOND_CHAPTER).collect { second += it } }
        runCurrent()
        signals.emit(LiveSignal.Opened)
        runCurrent()
        signals.emit(discussion(SECOND_CHAPTER))
        signals.emit(LiveSignal.Received(ServerSentEvent("messaging", """{"chapterId":7}""")))
        signals.emit(discussion(FIRST_CHAPTER))
        runCurrent()

        assertEquals(1, connections)
        assertEquals(listOf(FIRST_CHAPTER, SECOND_CHAPTER), followed.sorted())
        assertEquals(listOf(LiveSignal.Opened, discussion(FIRST_CHAPTER)), first)
        assertEquals(listOf(LiveSignal.Opened, discussion(SECOND_CHAPTER)), second)
    }

    @Test
    fun theChapterIsFollowedAgainAtEachOpeningOfTheStreamAndLeftAtTheEnd() = runTest {
        val api = api()
        val received = mutableListOf<LiveSignal>()

        val reader = backgroundScope.launch { api.connect(FIRST_CHAPTER).collect { received += it } }
        runCurrent()
        signals.emit(LiveSignal.Opened)
        runCurrent()
        signals.emit(LiveSignal.Opened)
        runCurrent()
        reader.cancel()
        runCurrent()

        assertEquals(listOf(FIRST_CHAPTER, FIRST_CHAPTER), followed)
        assertEquals(listOf(LiveSignal.Opened, LiveSignal.Opened), received)
        assertEquals(listOf(FIRST_CHAPTER), unfollowed)
    }

    @Test
    fun aStreamTheServerDoesNotKnowYetFailsForAnotherAttemptAndAnUnknownChapterIsRefused() = runTest {
        followAnswer = ApiResult.Error(CONFLICT, "No stream")

        val conflict = failureOf(api())

        followAnswer = ApiResult.Error(NOT_FOUND, "No chapter")

        val missing = failureOf(api())

        assertTrue(conflict is IOException)
        assertEquals(NOT_FOUND, (missing as LiveStreamRefusedException).status)
    }

    private fun TestScope.api(): FollowedChapterLiveApi {
        val connection: Flow<LiveSignal> = flow {
            connections++
            signals.collect { emit(it) }
        }

        val keepOpen = tap.watch(connection).shareIn(backgroundScope, SharingStarted.WhileSubscribed())

        return FollowedChapterLiveApi(
            tap,
            keepOpen,
            follow = { chapterId -> followAnswer.also { followed += chapterId } },
            unfollow = { chapterId -> unfollowed += chapterId },
            scope = backgroundScope,
        )
    }

    private suspend fun TestScope.failureOf(api: FollowedChapterLiveApi): Throwable? {
        var failure: Throwable? = null

        backgroundScope.launch {
            try {
                api.connect(FIRST_CHAPTER).collect {}
            } catch (error: IOException) {
                failure = error
            } catch (error: LiveStreamRefusedException) {
                failure = error
            }
        }

        runCurrent()
        signals.emit(LiveSignal.Opened)
        runCurrent()

        return failure
    }

    private fun discussion(chapterId: Long) =
        LiveSignal.Received(ServerSentEvent("discussion", """{"chapterId":$chapterId,"kind":"CHAPTER_COMMENT"}"""))
}
