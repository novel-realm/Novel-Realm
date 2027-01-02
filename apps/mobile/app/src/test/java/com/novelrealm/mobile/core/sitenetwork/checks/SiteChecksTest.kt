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
private class FakeStep(override val needsMember: Boolean = false) : CheckStep {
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
    private val member = FakeStep(needsMember = true)

    @Test
    fun theCallsThatMeetTheCheckOfOneHostWaitForOneAnswer() = runTest {
        val checks = SiteChecks(listOf(step), backgroundScope)
        val calls = listOf("https://a.example/1", "https://a.example/2", "https://b.example/")
            .map { async { checks.Attempt().pass(checkAt(it)) } }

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
            val call = async { checks.Attempt().pass(checkAt("https://a.example/")) }

            runCurrent()
            step.asked[round].second.complete(round == 0)

            assertEquals(round == 0, call.await())
        }
    }

    @Test
    fun theStepsAreTriedInOrderUntilOnePasses() = runTest {
        val last = FakeStep()
        val checks = SiteChecks(listOf(step, last), backgroundScope)
        val refused = async { checks.Attempt().pass(checkAt("https://a.example/")) }

        runCurrent()
        assertTrue(last.asked.isEmpty())
        step.asked.single().second.complete(false)
        runCurrent()
        last.asked.single().second.complete(false)

        assertFalse(refused.await())

        val passed = async { checks.Attempt().pass(checkAt("https://a.example/")) }

        runCurrent()
        step.asked.last().second.complete(true)

        assertTrue(passed.await())
        assertEquals(1, last.asked.size)
    }

    @Test
    fun aSecondCheckAfterTheHiddenBrowserGoesToTheMemberOnce() = runTest {
        val attempt = SiteChecks(listOf(step, member), backgroundScope).Attempt()
        val check = checkAt("https://a.example/")
        val passed = async { attempt.pass(check) }

        runCurrent()
        step.asked.single().second.complete(true)
        assertTrue(passed.await())

        val again = async { attempt.pass(check) }

        runCurrent()

        assertEquals(listOf("a.example"), step.useless)
        assertEquals(emptyList<String>(), member.useless)

        member.asked.single().second.complete(true)
        assertTrue(again.await())
        assertFalse(attempt.pass(check))
        assertEquals(listOf("a.example"), member.useless)
    }

    @Test
    fun aPreloadStillAsksNobodyWhenTheHiddenBrowserDidNotHelp() = runTest {
        val attempt = SiteChecks(listOf(step, member), backgroundScope).Attempt()
        val check = checkAt("https://a.example/")
        val ahead = async(Unattended) { attempt.pass(check) && attempt.pass(check) }

        runCurrent()
        step.asked.single().second.complete(true)

        assertFalse(ahead.await())
        assertTrue(member.asked.isEmpty())
    }

    @Test
    fun whatTheAppDoesByItselfTriesAllButTheMemberWhoIsAskedOnceTheyWantThePage() = runTest {
        val checks = SiteChecks(listOf(member, step), backgroundScope)
        val check = checkAt("https://a.example/")
        val ahead = async(Unattended) { checks.Attempt().pass(check) }

        runCurrent()
        step.asked.single().second.complete(false)

        assertFalse(ahead.await())
        assertTrue(member.asked.isEmpty())

        val opened = async { checks.Attempt().pass(check) }

        runCurrent()
        step.asked.last().second.complete(false)
        runCurrent()
        member.asked.single().second.complete(true)

        assertTrue(opened.await())
    }

    @Test
    fun anExplicitVisitJoiningASilentSearchCanAskWhenTheSharedAttemptFails() = runTest {
        val checks = SiteChecks(listOf(step, member), backgroundScope)
        val search = async(Unattended) { checks.Attempt().pass(checkAt("https://a.example/search")) }

        runCurrent()

        val visit = async { checks.Attempt().pass(checkAt("https://a.example/browse")) }

        runCurrent()
        step.asked.single().second.complete(false)
        runCurrent()

        assertFalse(search.await())
        assertEquals("https://a.example/browse", member.asked.single().first)
        member.asked.single().second.complete(true)
        assertTrue(visit.await())
    }

    @Test
    fun whatTheAppDoesByItselfWaitsForACheckTheMemberIsPassing() = runTest {
        val checks = SiteChecks(listOf(step, member), backgroundScope)
        val check = checkAt("https://a.example/")
        val opened = async { checks.Attempt().pass(check) }

        runCurrent()
        step.asked.single().second.complete(false)
        runCurrent()

        val ahead = async(Unattended) { checks.Attempt().pass(check) }

        runCurrent()
        member.asked.single().second.complete(true)

        assertEquals(listOf(true, true), listOf(opened.await(), ahead.await()))
        assertEquals(1, step.asked.size)
    }
}
