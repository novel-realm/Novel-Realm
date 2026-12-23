package com.novelrealm.mobile.feature.novel.opening

import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val OPENING_MILLIS = 300L

class NovelOpeningTest {

    @Test
    fun aListDrawnHoldsStillUntilThePageOpenedThenTakesItsLatestChange() = runTest {
        val shown = mutableListOf<Pair<Long, Int>>()
        val lists = flow {
            emit(0)
            emit(10)
            delay(100)
            emit(11)
            delay(100)
            emit(12)
            delay(300)
            emit(13)
        }

        launch {
            lists.settledWhileOpening(OPENING_MILLIS.milliseconds) { it == 0 }.collect { shown += currentTime to it }
        }

        advanceTimeBy(OPENING_MILLIS - 1)

        val duringTheOpening = shown.map { it.second }

        advanceUntilIdle()

        assertEquals(listOf(0, 10) to listOf(OPENING_MILLIS to 12, 500L to 13), duringTheOpening to shown.drop(2))
    }

    @Test
    fun aListStillBeingDrawnWhenThePageOpenedIsDrawnToItsEnd() = runTest {
        val shown = mutableListOf<Int>()
        val lists = flow {
            emit(10)
            delay(OPENING_MILLIS * 2)
            emit(11)
        }

        lists.settledWhileOpening(OPENING_MILLIS.milliseconds) { it == 0 }.collect {
            delay(OPENING_MILLIS + 1)
            shown += it
        }

        assertEquals(listOf(10, 11), shown)
    }
}
