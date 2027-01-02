package com.novelrealm.mobile.core.ui.siteerror

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareChallengeException
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareSolveException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.core.sitenetwork.sites.SiteRateLimitedException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

private const val PAGE = "https://lumiere.example.org/novels/a"

class SiteErrorTextTest {

    @Test
    fun cloudflareSendsTheMemberToTheWebViewAndOnlyCloudflareDoes() {
        val challenge = CloudflareChallengeException(PAGE)
        val solve = CloudflareSolveException(PAGE, CloudflareSolveException.Reason.FAILED)

        assertEquals(UiText.Resource(R.string.error_site_cloudflare_message), siteErrorText(challenge))
        assertEquals(UiText.Resource(R.string.error_site_cloudflare_message), siteErrorText(solve))
    }

    @Test
    fun theCheckOfAnubisSendsTheMemberToTheWebViewAsCloudflareDoes() {
        assertEquals(UiText.Resource(R.string.error_site_cloudflare_message),
            siteErrorText(BrowserCheckException(PAGE)))
    }

    @Test
    fun aCheckAndAPauseReadTheSameInTheReaderAsInExplorer() {
        assertEquals(siteErrorText(CloudflareChallengeException(PAGE)), UiText.Resource(SiteFailure.CHALLENGE.message))
        assertEquals(siteErrorText(SiteRateLimitedException(PAGE, null)),
            UiText.Resource(SiteFailure.RATE_LIMITED.message))
    }

    @Test
    fun aSiteErrorNamesItsHostAndTheOthersSayWhatFailed() {
        assertEquals(UiText.Resource(R.string.error_site_rate_limited_message),
            siteErrorText(SiteRateLimitedException(PAGE, null)))
        assertEquals(UiText.Resource(R.string.error_site_unreadable_message, listOf("lumiere.example.org")),
            siteErrorText(SiteException(PAGE, "no chapter list")))
        assertEquals(UiText.Resource(R.string.error_site_connection_message), siteErrorText(IOException("offline")))
        assertEquals(UiText.Resource(R.string.error_site_failed_message), siteErrorText(IllegalStateException("parse")))
    }

    @Test
    fun anExtensionSaysWhatIsWrongInTheWordsOfItsAuthor() {
        val words = "Log in on the site first"

        assertEquals(UiText.Raw(words), siteErrorText(ExtensionException(words)))
        assertEquals(UiText.Resource(R.string.error_site_failed_message), siteErrorText(ExtensionException("")))
    }

    @Test
    fun anHttpStatusIsNamedWithTheWebViewToCheckTheSiteIn() {
        val texts = listOf(403, 404, 503).map { siteErrorText(HttpException(it, PAGE)) }

        assertEquals(listOf(403, 404, 503).map { UiText.Resource(R.string.error_site_http_message, listOf(it)) }, texts)
    }
}
