package com.novelrealm.mobile.core.ui.noticequeue

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private val REFUSED = ApiResult.Error(500, "refused")
private val LOST = ApiResult.Error(null, "lost")

@OptIn(ExperimentalCoroutinesApi::class)
class ImmediateGesturesTest {
    private val drawn = mutableListOf<String>()

    private fun gesture(name: String, answer: CompletableDeferred<ApiResult<Int>>) =
        ImmediateGesture({ drawn += "$name shown" }, { drawn += "$name undone ${it.code}" }, answer::await)

    @Test
    fun aGestureShowsAtOnceThenTakesTheAnswerOrGoesBack() = runTest(UnconfinedTestDispatcher()) {
        val gestures = ImmediateGestures<Long>(backgroundScope)
        val confirmed = CompletableDeferred<ApiResult<Int>>()
        val refused = CompletableDeferred<ApiResult<Int>>()

        gestures.run(1, gesture("like", confirmed)) { drawn += "like is $it" }
        gestures.run(2, gesture("vote", refused))
        assertEquals(listOf("like shown", "vote shown"), drawn)

        confirmed.complete(ApiResult.Success(7))
        refused.complete(REFUSED)

        assertEquals(listOf("like shown", "vote shown", "like is 7", "vote undone 500"), drawn)
    }

    @Test
    fun aLostAnswerIsAskedForOnceMoreBeforeTheGestureGoesBack() = runTest(UnconfinedTestDispatcher()) {
        val gestures = ImmediateGestures<Long>(backgroundScope)

        listOf(listOf(LOST, ApiResult.Success(7)), listOf(LOST, LOST), listOf(REFUSED)).forEachIndexed { key, answers ->
            val left = ArrayDeque(answers)

            gestures.run(key.toLong(), ImmediateGesture({}, { drawn += "undone ${it.code}" }) { left.removeFirst() }) {
                drawn += "like is $it"
            }
        }

        assertEquals(listOf("like is 7", "undone null", "undone 500"), drawn)
    }

    @Test
    fun aSecondTapOnTheSameKeyIsIgnoredUntilTheFirstCameBack() = runTest(UnconfinedTestDispatcher()) {
        val gestures = ImmediateGestures<Long>(backgroundScope)
        val first = CompletableDeferred<ApiResult<Int>>()

        gestures.run(1, gesture("first", first))
        gestures.run(1, gesture("second", CompletableDeferred()))
        first.complete(REFUSED)
        gestures.run(1, gesture("third", CompletableDeferred()))

        assertEquals(listOf("first shown", "first undone 500", "third shown"), drawn)
    }

    @Test
    fun aGestureStillWaitingForTheNetworkIsSentOnceItsScreenHasClosed() = runTest(UnconfinedTestDispatcher()) {
        val screen = CoroutineScope(coroutineContext + Job())
        val connected = CompletableDeferred<Unit>()
        val sent = mutableListOf<String>()

        ImmediateGestures<Long>(screen).run(1, ImmediateGesture({}, {}) {
            connected.await()
            sent += "like"
            ApiResult.Success(sent.size)
        })

        screen.cancel()
        connected.complete(Unit)

        assertEquals(listOf("like"), sent)
    }
}
