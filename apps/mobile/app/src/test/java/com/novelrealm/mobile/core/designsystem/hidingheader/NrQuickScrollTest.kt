package com.novelrealm.mobile.core.designsystem.hidingheader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NrQuickScrollTest {
    private val scroll = NrQuickScroll()

    @Test
    fun aDragMustExceedTheThresholdInEitherDirection() {
        val results = listOf(100f, 93f, -93f, 93.01f, -93.01f).mapIndexed { index, pixels ->
            scroll.moved(pixels, userInput = true)
            scroll.endFrame(index * 50_000_000L)
        }

        assertEquals(listOf(false, false, false, true, true), results)
    }

    @Test
    fun refreshRateDoesNotChangeTheThreshold() {
        val results = listOf(60, 90, 120).map { hz ->
            val detector = NrQuickScroll()
            val interval = 1_000_000_000L / hz

            detector.endFrame(0)
            detector.moved(1_850f / hz, userInput = true)

            val slow = detector.endFrame(interval)
            detector.moved(-1_870f / hz, userInput = true)

            slow to detector.endFrame(interval * 2)
        }

        assertEquals(List(3) { false to true }, results)
    }

    @Test
    fun severalEventsInOneFrameCountOnceAndAnOppositeMovementCancelsOut() {
        scroll.endFrame(0)

        val requests = listOf(15f, 12f, 11f).map { scroll.moved(it, userInput = true) }
        val quick = scroll.endFrame(20_000_000)
        scroll.moved(90f, userInput = true)
        scroll.moved(-80f, userInput = true)

        assertEquals(listOf(true, false, false, true, false), requests + quick + scroll.endFrame(40_000_000))
    }

    @Test
    fun sideEffectsOnlyCountDuringAFlingReleasedAboveTheThreshold() {
        scroll.endFrame(0)

        val results = listOf(0f, -1_860f, 1_860f, -3_000f, 3_000f, 0f).mapIndexed { index, velocity ->
            scroll.flingVelocity = velocity
            scroll.moved(-300f, userInput = false) && scroll.endFrame((index + 1) * 20_000_000L)
        }

        assertEquals(listOf(false, false, false, true, true, false), results)
    }

    @Test
    fun roundedFrameAndTouchTimesAtTheThresholdKeepTheControls() {
        scroll.endFrame(0)
        scroll.moved(31f, userInput = true, inputNanos = 16_666_666)

        val atSixty = scroll.endFrame(16_666_666)
        scroll.moved(35.341797f, userInput = true, inputNanos = 35_666_666)

        assertEquals(false to false, atSixty to scroll.endFrame(33_333_332))
    }

    @Test
    fun aLateBatchOfSlowDragEventsDoesNotMasqueradeAsAQuickFrame() {
        scroll.moved(1f, userInput = true, inputNanos = 0)
        scroll.endFrame(0)

        scroll.moved(18f, userInput = true, inputNanos = 10_000_000)
        scroll.moved(18f, userInput = true, inputNanos = 20_000_000)

        val batched = scroll.endFrame(16_666_667)
        scroll.moved(38f, userInput = true, inputNanos = 40_000_000)

        assertEquals(false to true, batched to scroll.endFrame(33_333_334))
    }

    @Test
    fun aDragAgainstTheEndRequestsNoFrame() {
        assertFalse(scroll.moved(0f, userInput = true))
    }
}
