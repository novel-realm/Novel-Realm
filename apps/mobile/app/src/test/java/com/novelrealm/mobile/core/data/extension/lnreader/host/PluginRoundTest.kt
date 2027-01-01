package com.novelrealm.mobile.core.data.extension.lnreader.host

import kotlin.time.Duration
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginRoundTest {

    private val round = PluginRound()

    private fun busyTimeLater(): Duration {
        Thread.sleep(2)

        return round.busyTime()
    }

    @Test
    fun theRestOfAProgramBetweenItsCallsIsNotTimeItTook() = runTest {
        val before = busyTimeLater()

        round.during { }

        assertEquals(listOf(Duration.ZERO, Duration.ZERO), listOf(before, busyTimeLater()))
    }

    @Test
    fun aCallTakesTimeExceptWhileItWaitsForItsSite() = runTest {
        val (running, waiting) = round.during { busyTimeLater() to round.waitFor { busyTimeLater() } }

        assertTrue("$running", running > Duration.ZERO)
        assertEquals(Duration.ZERO, waiting)
    }
}
