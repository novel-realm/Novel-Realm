package com.novelrealm.mobile.core.sitenetwork.checks

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun checkAt(url: String) = SiteCheck(url.toHttpUrl(), userAgent = null)

/** A step that gives each check it is asked for the answer the test then completes. */
private class FakeStep : CheckStep {
    val asked = mutableListOf<Pair<String, CompletableDeferred<Boolean>>>()
    val useless = mutableListOf<String>()

    override suspend fun pass(check: SiteCheck): Boolean =
        CompletableDeferred<Boolean>().also { asked += check.url.toString() to it }.await()

    override fun didNotHelp(check: SiteCheck) {
        useless += check.url.host
    }
}

class SiteChecksTest {

    private val step = FakeStep()

    @Test
    fun theCallsThatMeetTheCheckOfOneHostWaitForOneAnswer() = runTest {
        val checks = SiteChecks(listOf(step), backgroundScope)
        val calls = listOf("https://a.example/1", "https://a.example/2", "https://b.example/")
            .map { async { checks.pass(checkAt(it)) } }

        runCurrent()

        assertEquals(listOf("https://a.example/1", "https://b.example/"), step.asked.map { it.first })

        step.asked[0].second.complete(true)
        step.asked[1].second.complete(false)

        assertEquals(listOf(true, true, false), calls.map { it.await() })
    }

    @Test
    fun aCheckMetLaterIsAskedAnew() = runTest {
        val checks = SiteChecks(listOf(step), backgroundScope)

        repeat(2) { round ->
            val call = async { checks.pass(checkAt("https://a.example/")) }

            runCurrent()
            step.asked[round].second.complete(round == 0)

            assertEquals(round == 0, call.await())
        }
    }

    @Test
    fun theStepsAreTriedInOrderUntilOnePasses() = runTest {
        val last = FakeStep()
        val checks = SiteChecks(listOf(step, last), backgroundScope)
        val refused = async { checks.pass(checkAt("https://a.example/")) }

        runCurrent()
        assertTrue(last.asked.isEmpty())
        step.asked.single().second.complete(false)
        runCurrent()
        last.asked.single().second.complete(false)

        assertFalse(refused.await())

        val passed = async { checks.pass(checkAt("https://a.example/")) }

        runCurrent()
        step.asked.last().second.complete(true)

        assertTrue(passed.await())
        assertEquals(1, last.asked.size)
    }

    @Test
    fun aCheckThatDidNotHelpIsToldToEveryStep() = runTest {
        SiteChecks(listOf(step), backgroundScope).didNotHelp(checkAt("https://a.example/"))

        assertEquals(listOf("a.example"), step.useless)
    }
}
