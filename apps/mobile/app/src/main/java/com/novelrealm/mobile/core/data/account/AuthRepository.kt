package com.novelrealm.mobile.core.data.account

import com.novelrealm.client.api.AuthApi
import com.novelrealm.client.model.LoginRequest
import com.novelrealm.client.model.RegisterRequest
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.hasReason
import com.novelrealm.mobile.core.network.safeApiCall
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED

/** The reason of a registration refused for an address an account already has. */
private const val EMAIL_TAKEN = "EMAIL_TAKEN"

/**
 * Signs the user in and out. The session lives in the shared [SessionStore], so that an expiry the network layer
 * detects and a sign-in or sign-out the user asks for change the same observable state.
 *
 * [unregisterDevice] runs first on a sign-out, while the token still authenticates the calls: the server then stops
 * sending the push notifications of the account to this phone.
 */
class AuthRepository(
    private val authApi: AuthApi,
    private val session: SessionStore,
    private val unregisterDevice: suspend () -> Unit = {},
) {

    suspend fun login(email: String, password: String): ApiResult<Unit> {
        val request = LoginRequest(email = email.trim(), password = password)

        return when (val result = safeApiCall { authApi.login(request) }) {
            is ApiResult.Success -> {
                session.onAuthenticated(result.data.token, result.data.pseudo, result.data.id)
                ApiResult.Success(Unit)
            }
            is ApiResult.Error -> result
        }
    }

    /**
     * Registration returns no token, so a login with the same credentials follows it to open the session. When that
     * login was lost on the way, the account exists and the next try meets its own address: the login goes again, and
     * the address counts as taken only when these credentials do not open it.
     */
    suspend fun register(pseudo: String, email: String, password: String): ApiResult<Unit> {
        val request = RegisterRequest(pseudo = pseudo.trim(), email = email.trim(), password = password)

        return when (val registration = safeApiCall { authApi.register(request) }) {
            is ApiResult.Error -> if (registration.hasReason(EMAIL_TAKEN, HTTP_CONFLICT)) {
                login(email, password).refusedAs(registration)
            } else {
                registration
            }
            is ApiResult.Success -> login(email, password)
        }
    }

    private fun ApiResult<Unit>.refusedAs(registration: ApiResult.Error): ApiResult<Unit> =
        if (this is ApiResult.Error && code == HTTP_UNAUTHORIZED) registration else this

    /** Tells the server on a best-effort basis: the local session closes even offline, whatever the call returns. */
    suspend fun logout() {
        unregisterDevice()
        safeApiCall { authApi.logout() }
        session.onLoggedOut()
    }
}
