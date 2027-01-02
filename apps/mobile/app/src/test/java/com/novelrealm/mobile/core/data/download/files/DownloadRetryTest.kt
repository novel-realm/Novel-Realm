package com.novelrealm.mobile.core.data.download.files

import com.novelrealm.mobile.core.data.chaptertext.siteError
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import kotlin.time.Duration.Companion.seconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val PAGE = "https://chikaritranslations.com/novels/la-vigie/2"

class DownloadRetryTest {

    @Test
    fun aChapterWhoseTextWasNotFoundIsNotAskedForAgain() {
        assertNull(retryDelay(siteError(SiteFailure.NO_TEXT, PAGE), attempts = 0))
    }

    @Test
    fun aSiteThatFailedIsAskedAgainLaterEachTime() {
        val failure = siteError(SiteFailure.DOWN, PAGE)

        assertEquals(listOf(2.seconds, 4.seconds, 8.seconds), List(3) { retryDelay(failure, attempts = it) })
    }
}
