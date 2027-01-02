package com.novelrealm.mobile.core.sitenetwork.checks

import com.novelrealm.mobile.core.data.source.recorded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun page(title: String, body: String = "") = "<html><head><title>$title</title></head><body>$body</body></html>"

class CheckPageTest {

    @Test
    fun aCheckIsKnownByItsTitleWhateverItsCaseAndTheSpacesAround() {
        val titles = listOf("Just a moment...", " Un instant... ", "BOT VERIFICATION",
            "Attention Required! | Cloudflare",
            "Access denied | novels.example used Cloudflare to restrict access")

        assertEquals(titles, titles.filter { isCheckPage(page(it)) })
    }

    @Test
    fun aCheckIsKnownByItsScriptUnderTheTitleOfTheSite() {
        val cloudflare = page("Novels", "<script>window._cf_chl_opt = {}</script>")

        assertTrue(isCheckPage(recorded("royalroad/anubis.html")))
        assertTrue(isCheckPage(cloudflare))
        assertTrue(isCloudflarePage(cloudflare))
        assertFalse(isCloudflarePage(recorded("royalroad/anubis.html")))
    }

    @Test
    fun aPageOfTheSiteIsNoCheckEvenWhenItSpeaksOfOne() {
        val chapter = page("Chapter 3 - Just a moment... of rest", "<p>Attention required! she said. Cloudflare.</p>")

        assertFalse(isCheckPage(chapter))
        assertFalse(isCheckPage(page("")))
        assertFalse(isCheckPage(""))
    }
}
