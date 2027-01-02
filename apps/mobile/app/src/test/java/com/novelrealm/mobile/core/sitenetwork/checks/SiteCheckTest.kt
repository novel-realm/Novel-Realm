package com.novelrealm.mobile.core.sitenetwork.checks

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val PAGE = "https://novels.example/novel/1?page=2"
private const val CHECK = "<html><head><title>Just a moment...</title></head></html>"

class SiteCheckTest {

    private val asked = Request.Builder().url(PAGE).header("User-Agent", "Chrome/150").build()

    private fun answer(body: String, type: String, request: Request = asked, vararg headers: Pair<String, String>) =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .body(body.toResponseBody(type.toMediaType())).build()

    @Test
    fun aPageThatIsACheckNamesItsAddressAndTheBrowserThatAsked() {
        val answer = answer(CHECK, "text/html; charset=utf-8")

        assertEquals(SiteCheck(asked.url, "Chrome/150"), answer.siteCheck())
        assertEquals(CHECK, answer.body.string())
    }

    @Test
    fun theHeaderOfCloudflareTellsItsCheckWhateverTheBody() {
        val answer = answer("{}", "application/json", asked, "cf-mitigated" to "challenge", "Server" to "cloudflare")

        assertEquals(SiteCheck(asked.url, "Chrome/150"), answer.siteCheck())
    }

    @Test
    fun whatIsNoPageIsNoCheck() {
        assertNull(answer(CHECK, "application/json").siteCheck())
        assertNull(answer("<title>Novel</title>", "text/html").siteCheck())
    }

    @Test
    fun aCheckMetByAnotherMethodThanGetIsMetAgainAtTheRootOfTheSite() {
        val search = asked.newBuilder().post("q=river".toRequestBody()).build()

        assertEquals("https://novels.example/", answer(CHECK, "text/html", search).siteCheck()?.url.toString())
    }
}
