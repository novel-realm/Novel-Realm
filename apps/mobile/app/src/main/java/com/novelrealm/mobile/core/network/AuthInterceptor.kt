package com.novelrealm.mobile.core.network

import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response

/** The code of the 401 the API answers to the token of an account deleted since, on another device or the web site. */
const val ACCOUNT_DELETED_REASON = "ACCOUNT_DELETED"

/** An error body of the API is a few hundred bytes: a longer one is not read to find its code. */
private const val ERROR_BODY_PEEK = 16_384L

/**
 * Carries the session token on every authenticated call, ends the session when the server refuses it, and adopts the
 * token the server re-issues halfway through its life, so that an active reader is never sent back to the login.
 *
 * The public `/api/auth/` endpoints are left out: they need no token, and a 401 there means wrong credentials, not an
 * expired session. A 401 for a token the app has replaced in the meantime ends nothing either: a password change
 * refuses the tokens issued before it, and a call that left with the old one may answer after the new one arrived.
 * For the same reason [adoptToken] receives the token the call left with beside the renewed one.
 * [onUnauthorized] receives the code of the refusal, [ACCOUNT_DELETED_REASON] when the account itself is gone.
 */
class AuthInterceptor(
    private val readToken: () -> String?,
    private val adoptToken: (used: String, refreshed: String) -> Unit,
    private val onUnauthorized: (reason: String?) -> Unit,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = readToken()?.takeIf { it.isNotBlank() }

        if (token == null || request.isAuthEndpoint()) return chain.proceed(request)

        val response = chain.proceed(request.withBearer(token))

        if (response.code == HTTP_UNAUTHORIZED && readToken() == token) onUnauthorized(response.reason())
        adoptRefreshedToken(response, token)

        return response
    }

    private fun adoptRefreshedToken(response: Response, usedToken: String) {
        val refreshed = response.header(REFRESHED_TOKEN_HEADER)

        if (!refreshed.isNullOrBlank() && refreshed != usedToken) adoptToken(usedToken, refreshed)
    }

    private fun Response.reason(): String? = errorCodeOf(peekBody(ERROR_BODY_PEEK).string())

    private fun Request.isAuthEndpoint(): Boolean = url.encodedPath.contains(AUTH_PATH)

    private fun Request.withBearer(token: String): Request =
        newBuilder().header(AUTHORIZATION_HEADER, "$BEARER_PREFIX$token").header("X-Inbox", "2").build()

    companion object {
        /** Must stay equal to `AuthenticationService.REFRESHED_TOKEN_HEADER` in the API. */
        const val REFRESHED_TOKEN_HEADER = "X-Refreshed-Token"

        private const val AUTHORIZATION_HEADER = "Authorization"
        private const val BEARER_PREFIX = "Bearer "
        private const val AUTH_PATH = "/api/auth/"
    }
}
