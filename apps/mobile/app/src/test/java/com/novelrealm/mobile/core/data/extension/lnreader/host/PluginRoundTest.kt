package com.novelrealm.mobile.core.data.extension.lnreader.host

import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.time.Duration
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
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

    @Test
    fun whatAProgramAsksItsSiteKnowsThatTheMemberIsNotWaiting() = runTest {
        val asked = listOf(Unattended, EmptyCoroutineContext).map { call ->
            // The engine calls back from a scope of its own, which carries nothing of the call.
            withContext(call) { round.during { backgroundScope.async { round.waitFor { isUnattended() } }.await() } }
        }

        assertEquals(listOf(true, false), asked)
    }

    private suspend fun isUnattended() = currentCoroutineContext()[Unattended.Key] != null
}
