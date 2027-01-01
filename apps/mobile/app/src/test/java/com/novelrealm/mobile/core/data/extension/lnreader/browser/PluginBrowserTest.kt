package com.novelrealm.mobile.core.data.extension.lnreader.browser

import com.novelrealm.mobile.core.sitenetwork.checks.CheckStep
import com.novelrealm.mobile.core.sitenetwork.checks.SiteCheck
import com.novelrealm.mobile.core.sitenetwork.checks.SiteChecks
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginBrowserTest {

    private val address = "https://books.example/1".toHttpUrl()
    private val options = BrowseOptions(waitForSelector = "article", userAgent = "Browser")
    private val check = BrowsedPage(false, "https://books.example/check", "", "", isCheck = true)
    private val chapter = BrowsedPage(true, address.toString(), "<article>Moon</article>", "Moon")
    private val prompts = mutableListOf<Boolean>()

    private fun step(member: Boolean) = object : CheckStep {
        override val needsMember = member

        override suspend fun pass(check: SiteCheck): Boolean {
            assertEquals(SiteCheck(this@PluginBrowserTest.check.url.toHttpUrl(), options.userAgent), check)

            prompts += member

            return true
        }
    }

    @Test
    fun theBrowserReopensTheOriginalChapterWithItsOptionsAfterEachStep() = runTest {
        val checks = SiteChecks(listOf(step(false), step(true)), backgroundScope)
        val browser = PluginBrowser { url, settings ->
            assertEquals(address, url)
            assertEquals(options, settings)

            if (prompts.lastOrNull() == true) chapter else check
        }

        assertEquals(chapter, browser.openThroughChecks(address, options, checks))
        assertEquals(listOf(false, true), prompts)
    }

    @Test
    fun theBrowserStopsIfTheSiteStillRefusesTheMember() = runTest {
        val checks = SiteChecks(listOf(step(false), step(true)), backgroundScope)
        val browser = PluginBrowser { _, _ -> check }
        val result = runCatching { browser.openThroughChecks(address, options, checks) }

        assertTrue(result.exceptionOrNull() is BrowserCheckException)
        assertEquals(listOf(false, true), prompts)
    }
}
