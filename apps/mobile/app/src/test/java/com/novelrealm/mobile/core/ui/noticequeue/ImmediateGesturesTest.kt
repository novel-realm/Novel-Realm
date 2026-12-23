package com.novelrealm.mobile.core.ui.noticequeue

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private val REFUSED = ApiResult.Error(500, "refused")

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
    fun aSecondTapOnTheSameKeyIsIgnoredUntilTheFirstCameBack() = runTest(UnconfinedTestDispatcher()) {
        val gestures = ImmediateGestures<Long>(backgroundScope)
        val first = CompletableDeferred<ApiResult<Int>>()

        gestures.run(1, gesture("first", first))
        gestures.run(1, gesture("second", CompletableDeferred()))
        first.complete(REFUSED)
        gestures.run(1, gesture("third", CompletableDeferred()))

        assertEquals(listOf("first shown", "first undone 500", "third shown"), drawn)
    }
}
