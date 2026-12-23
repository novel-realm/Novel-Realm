package com.novelrealm.mobile.feature.reader.readtime

import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TestTimeSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadTimerTest {

    private val time = TestTimeSource()
    private val timer = ReadTimer(time)

    @Test
    fun aPageLeftOpenCountsFiveMinutesPastItsLastMovement() {
        timer.start()
        time += 4.minutes
        timer.onMoved()
        time += 8.hours

        assertEquals(9.minutes, timer.stop())
    }

    @Test
    fun theNextMovementStartsTheTimeAgain() {
        timer.start()
        time += 8.hours
        timer.onMoved()
        time += 2.minutes
        timer.onMoved()
        time += 1.minutes

        assertEquals(8.minutes, timer.stop())
    }

    @Test
    fun aPanelOverTheTextStopsTheTimeWhateverMovesUnderIt() {
        timer.start()
        time += 2.minutes
        timer.onCovered(true)
        time += 10.minutes
        timer.onMoved()
        time += 1.minutes
        timer.onCovered(false)
        time += 3.minutes

        assertEquals(5.minutes, timer.stop())
    }

    @Test
    fun aReaderLeftAndOpenedAgainUnderItsPanelCountsNothingUntilThePanelCloses() {
        timer.start()
        timer.onCovered(true)
        time += 1.minutes

        assertEquals(0.minutes, timer.stop())
        assertNull(timer.stop())

        time += 1.hours
        timer.start()
        time += 1.minutes
        timer.onCovered(false)
        time += 2.minutes

        assertEquals(2.minutes, timer.stop())
    }
}
