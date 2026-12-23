package com.novelrealm.mobile.core.data.chaptertext

import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.core.network.retryAfter
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareChallengeException
import com.novelrealm.mobile.core.sitenetwork.sites.CloudflareSolveException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.core.sitenetwork.sites.SiteRateLimitedException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PAGE = "https://chikaritranslations.com/novels/la-vigie/2"
private const val API = "https://chikaritranslations.com/api/novels/la-vigie/chapters/2"
private const val NOT_FOUND = 404
private const val GONE = 410
private const val SERVER_ERROR = 503

class SiteErrorTest {

    private fun failureOf(exception: IOException) = exception.toSiteError(PAGE).siteFailure

    @Test
    fun eachFailureOfASiteReachesTheReaderAsWhatTheMemberCanDo() {
        assertEquals(SiteFailure.LOCKED, failureOf(ChapterTextException.Locked(PAGE)))
        assertEquals(SiteFailure.NOT_FOUND, failureOf(ChapterTextException.Missing(PAGE)))
        assertEquals(SiteFailure.IMAGES_ONLY, failureOf(ChapterTextException.ImagesOnly(PAGE)))
        assertEquals(SiteFailure.DOWN, failureOf(ChapterTextException.TooShort(PAGE, 12)))
        assertEquals(SiteFailure.CHALLENGE, failureOf(CloudflareChallengeException(API)))
        assertEquals(SiteFailure.CHALLENGE,
            failureOf(CloudflareSolveException(API, CloudflareSolveException.Reason.FAILED)))
        assertEquals(SiteFailure.CHALLENGE, failureOf(BrowserCheckException(API)))
        assertEquals(SiteFailure.RATE_LIMITED, failureOf(SiteRateLimitedException(API, null)))
        assertEquals(SiteFailure.NOT_FOUND, failureOf(HttpException(NOT_FOUND, API)))
        assertEquals(SiteFailure.NOT_FOUND, failureOf(HttpException(GONE, API)))
        assertEquals(SiteFailure.DOWN, failureOf(HttpException(SERVER_ERROR, API)))
        assertEquals(SiteFailure.DOWN, failureOf(SiteException(API, "unreadable page")))
    }

    @Test
    fun theWebViewOpensThePageOfTheChapterRatherThanTheAddressThatFailed() {
        val error = CloudflareChallengeException(API).toSiteError(PAGE)

        assertEquals(PAGE, error.siteUrl)
        assertEquals(API, CloudflareChallengeException(API).toSiteError(null).siteUrl)
    }

    @Test
    fun aSiteThatAskedForAPauseSaysHowLong() {
        val error = SiteRateLimitedException(API, 90.seconds).toSiteError(PAGE)

        assertEquals(90.seconds, error.retryAfter)
        assertNull(SiteRateLimitedException(API, null).toSiteError(PAGE).retryAfter)
    }

    @Test
    fun aLostConnectionStaysOneSoTheReaderShowsTheDeviceOffline() {
        val error = SocketTimeoutException("timeout").toSiteError(PAGE)

        assertTrue(error.isConnectionFailure)
        assertNull(error.siteFailure)
        assertNull(error.siteUrl)
    }

    @Test
    fun aSiteFailureIsNoErrorOfTheServer() {
        val error = siteError(SiteFailure.DOWN, PAGE, "HTTP error 503")

        assertNull(error.code)
        assertFalse(error.isConnectionFailure)
        assertEquals("SITE_DOWN: HTTP error 503", error.message)
        assertNull(ApiResult.Error(SERVER_ERROR, "").siteFailure)
    }
}
