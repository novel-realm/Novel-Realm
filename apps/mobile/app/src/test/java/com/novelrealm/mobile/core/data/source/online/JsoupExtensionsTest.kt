package com.novelrealm.mobile.core.data.source.online

import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.recorded
import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import kotlinx.coroutines.test.runTest
import okhttp3.Headers.Companion.headersOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PAGE = "https://novels.example/novel/1"

class JsoupExtensionsTest {

    @Test
    fun theCheckOfAnubisInPlaceOfAnyPageIsAFailureTheWebViewPasses() = runTest {
        val checked = SiteStub { SiteAnswer(recorded("royalroad/anubis.html")) }
        val answered = SiteStub { SiteAnswer(recorded("royalroad/chapter.html")) }

        val failure = runCatching { checked.client.get(PAGE, headersOf()).asJsoup() }.exceptionOrNull()
        val page = answered.client.get(PAGE, headersOf()).asJsoup()

        assertEquals(PAGE, (failure as? BrowserCheckException)?.url)
        assertTrue(page.location() == PAGE && page.body().hasText())
    }
}
