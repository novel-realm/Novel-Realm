package com.novelrealm.mobile.core.sitenetwork.checks

import com.novelrealm.mobile.testing.ScreenshotApplication
import com.novelrealm.mobile.core.sitenetwork.webview.AndroidCookieJar
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val PAGE = "https://novels.example/novel/1"
private const val CHECK_HTML = "<html><head><title>Just a moment...</title></head></html>"
private const val NOVEL_HTML = "<html><head><title>A river</title></head></html>"

private fun checkAt(url: String) = SiteCheck(url.toHttpUrl(), userAgent = null)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class MemberCheckStoreTest {

    private val cookies = AndroidCookieJar().also { it.removeAll() }

    private var inFront = true

    private fun TestScope.memberCheck() =
        MemberCheckStore(cookies, { testScheduler.currentTime }, StandardTestDispatcher(testScheduler)) { inFront }

    private fun CoroutineScope.ask(check: MemberCheckStore, url: String = PAGE) = async { check.pass(checkAt(url)) }

    @Test
    fun theCheckIsPassedOnceTheSiteShowsAPageOfItsOwn() = runTest {
        val memberCheck = memberCheck()
        val answer = ask(memberCheck)

        runCurrent()

        val shown = checkNotNull(memberCheck.shown.value)

        shown.onPage(PAGE, CHECK_HTML)
        shown.onPage("https://guard.example/verify", NOVEL_HTML)
        runCurrent()

        assertTrue(answer.isActive)

        shown.onPage("https://www.novels.example/novel/1", NOVEL_HTML)

        assertTrue(answer.await())
        assertNull(memberCheck.shown.value)
    }

    @Test
    fun aNewClearancePassesTheCheckBeforeThePageMovesOn() = runTest {
        val memberCheck = memberCheck()
        val url = PAGE.toHttpUrl()

        cookies.saveFromResponse(url, listOfNotNull(Cookie.parse(url, "cf_clearance=old")))

        val answer = ask(memberCheck)

        runCurrent()
        memberCheck.shown.value?.onPage(PAGE, CHECK_HTML)

        assertTrue(answer.isActive)

        cookies.saveFromResponse(url, listOfNotNull(Cookie.parse(url, "cf_clearance=new")))
        memberCheck.shown.value?.onPage(PAGE, CHECK_HTML)

        assertTrue(answer.await())
    }

    @Test
    fun aSiteWhoseCheckTheMemberLeftIsNotShownAgainForFiveMinutes() = runTest {
        val memberCheck = memberCheck()
        val answer = ask(memberCheck)

        runCurrent()
        memberCheck.shown.value?.leave()

        assertFalse(answer.await())
        assertFalse(memberCheck.pass(checkAt(PAGE)))

        val elsewhere = ask(memberCheck, "https://other.example/")

        runCurrent()
        assertEquals("other.example", memberCheck.shown.value?.check?.url?.host)
        memberCheck.shown.value?.leave()
        elsewhere.await()
        advanceTimeBy(5.minutes)

        val later = ask(memberCheck)

        runCurrent()
        assertNotNull(memberCheck.shown.value)
        later.cancel()
    }

    @Test
    fun aSiteThatStillAnswersWithItsCheckIsNotShownAgain() = runTest {
        val memberCheck = memberCheck()

        memberCheck.didNotHelp(checkAt(PAGE))

        assertFalse(memberCheck.pass(checkAt(PAGE)))
    }

    @Test
    fun nothingIsShownWhileTheAppIsOutOfSight() = runTest {
        val memberCheck = memberCheck()

        inFront = false

        assertFalse(memberCheck.pass(checkAt(PAGE)))
        assertEquals(0, testScheduler.currentTime)

        inFront = true

        val answer = ask(memberCheck)

        runCurrent()
        assertNotNull(memberCheck.shown.value)
        answer.cancel()
    }

    @Test
    fun theChecksOfTwoSitesAreShownOneAfterTheOther() = runTest {
        val memberCheck = memberCheck()
        val first = ask(memberCheck)
        val second = ask(memberCheck, "https://other.example/")

        runCurrent()
        assertEquals("novels.example", memberCheck.shown.value?.check?.url?.host)
        memberCheck.shown.value?.onPage(PAGE, NOVEL_HTML)
        runCurrent()
        assertEquals("other.example", memberCheck.shown.value?.check?.url?.host)
        memberCheck.shown.value?.leave()

        assertEquals(listOf(true, false), listOf(first.await(), second.await()))
    }

    @Test
    fun aCheckLeftOpenIsGivenUpAfterFiveMinutes() = runTest {
        val memberCheck = memberCheck()

        assertFalse(memberCheck.pass(checkAt(PAGE)))
        assertEquals(5.minutes.inWholeMilliseconds, testScheduler.currentTime)
        assertNull(memberCheck.shown.value)
    }
}
