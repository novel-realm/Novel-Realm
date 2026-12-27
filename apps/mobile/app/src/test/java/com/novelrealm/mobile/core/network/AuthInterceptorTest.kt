package com.novelrealm.mobile.core.network

import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val TOKEN = "current-token"
private const val REISSUED_TOKEN = "reissued-token"
private const val NOVELS_URL = "http://localhost/api/novels"
private const val LOGIN_URL = "http://localhost/api/auth/login"
private const val OK = 200
private const val UNAUTHORIZED = 401
private const val DELETED_BODY =
    """{"status":401,"code":"ACCOUNT_DELETED","args":{},"message":"This account was deleted."}"""

class AuthInterceptorTest {

    private val session = SessionStub()

    @Test
    fun authenticatedCallCarriesTheBearerToken() {
        session.token = TOKEN

        val server = ServerStub()

        call(NOVELS_URL, server)

        assertEquals("Bearer $TOKEN", server.received?.header("Authorization"))
    }

    @Test
    fun everyAuthenticatedCallTellsTheServerItVeilsMarksAndKnowsTheNewNotices() {
        session.token = TOKEN

        val server = ServerStub()

        listOf("social/notifications", "social/notifications/unread-count", "notifications/stream",
            "messaging/stream?device=phone", "messaging/conversations/1/messages", "chapters/1/comments",
            "novels/1/reviews").forEach { path ->
            call("http://localhost/api/$path", server)
            assertEquals("2", server.received?.header("X-Inbox"))
        }
    }

    @Test
    fun callWithoutTokenGoesOutUnchanged() {
        val server = ServerStub()

        call(NOVELS_URL, server)

        assertNull(server.received?.header("Authorization"))
    }

    @Test
    fun authEndpointNeverCarriesTheToken() {
        session.token = TOKEN

        val server = ServerStub()

        call(LOGIN_URL, server)

        assertNull(server.received?.header("Authorization"))
    }

    @Test
    fun refusedTokenEndsTheSession() {
        session.token = TOKEN

        call(NOVELS_URL, ServerStub(code = UNAUTHORIZED))

        assertEquals(1, session.unauthorizedCount)
    }

    @Test
    fun aRefusalPassesItsCodeOnAndLeavesItsBodyToTheCaller() {
        session.token = TOKEN

        val body = call(NOVELS_URL, ServerStub(code = UNAUTHORIZED, body = DELETED_BODY))

        assertEquals(listOf(ACCOUNT_DELETED_REASON), session.reasons)
        assertEquals(DELETED_BODY, body)
    }

    @Test
    fun aRefusalWithoutBodyPassesNoCode() {
        session.token = TOKEN

        call(NOVELS_URL, ServerStub(code = UNAUTHORIZED))

        assertEquals(listOf<String?>(null), session.reasons)
    }

    @Test
    fun refusedTokenReplacedDuringTheCallLeavesTheNewSessionAlone() {
        session.token = TOKEN

        call(NOVELS_URL, ServerStub(code = UNAUTHORIZED, onReceive = { session.token = REISSUED_TOKEN }))

        assertEquals(0, session.unauthorizedCount)
    }

    @Test
    fun refusedLoginLeavesTheSessionAlone() {
        session.token = TOKEN

        call(LOGIN_URL, ServerStub(code = UNAUTHORIZED))

        assertEquals(0, session.unauthorizedCount)
    }

    @Test
    fun reissuedTokenReplacesTheCurrentOne() {
        session.token = TOKEN

        call(NOVELS_URL, ServerStub(refreshedToken = REISSUED_TOKEN))

        assertEquals(listOf(TOKEN to REISSUED_TOKEN), session.adoptedTokens)
    }

    @Test
    fun reissuedTokenIsIgnoredWhenUnchangedOrAnonymous() {
        session.token = TOKEN
        call(NOVELS_URL, ServerStub(refreshedToken = TOKEN))

        session.token = null
        call(NOVELS_URL, ServerStub(refreshedToken = REISSUED_TOKEN))

        assertEquals(emptyList<Pair<String, String>>(), session.adoptedTokens)
    }

    /** The body the caller reads once the interceptors are done. */
    private fun call(url: String, server: ServerStub): String {
        val interceptor = AuthInterceptor(
            readToken = { session.token },
            adoptToken = { used, refreshed -> session.adoptedTokens += used to refreshed },
            onUnauthorized = { reason ->
                session.unauthorizedCount += 1
                session.reasons += reason
            },
        )

        val client = OkHttpClient.Builder().addInterceptor(interceptor).addInterceptor(server).build()

        return client.newCall(Request.Builder().url(url).build()).execute().use { it.body.string() }
    }
}

private class SessionStub {
    var token: String? = null
    var adoptedTokens: List<Pair<String, String>> = emptyList()
    var unauthorizedCount = 0
    val reasons = mutableListOf<String?>()
}

/** Answers in place of the network, and keeps the request as it left the interceptors. */
private class ServerStub(
    private val code: Int = OK,
    private val body: String = "",
    private val refreshedToken: String? = null,
    private val onReceive: () -> Unit = {},
) : Interceptor {

    var received: Request? = null
        private set

    override fun intercept(chain: Interceptor.Chain): Response {
        received = chain.request()
        onReceive()

        val response = Response.Builder()
            .request(chain.request())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("stub")
            .body(body.toResponseBody())
        refreshedToken?.let { response.header(AuthInterceptor.REFRESHED_TOKEN_HEADER, it) }

        return response.build()
    }
}
