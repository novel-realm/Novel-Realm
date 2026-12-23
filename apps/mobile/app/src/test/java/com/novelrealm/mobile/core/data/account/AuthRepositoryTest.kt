package com.novelrealm.mobile.core.data.account

import com.novelrealm.client.model.LoginRequest
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isConnectionFailure
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import java.io.IOException
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private const val TOKEN = "header.payload.signature"

class AuthRepositoryTest {

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val authApi = FakeAuthApi()
    private val repository = AuthRepository(authApi, session)

    @Test
    fun aRegistrationSignsInWithTheTrimmedNamesAndTheSamePassword() = runTest {
        val logins = mutableListOf<LoginRequest>()
        authApi.onRegister = { user(42, it.pseudo) }
        authApi.onLogin = { request ->
            logins += request
            loginResponse(user(42, "Lectrice"), TOKEN)
        }

        repository.register(" Lectrice ", " lectrice@example.com ", "secret")

        assertEquals(listOf(LoginRequest(email = "lectrice@example.com", password = "secret")), logins)
        assertEquals("Lectrice", session.pseudo.value)
    }

    @Test
    fun aRegistrationTriedAgainAfterItsSignInWasLostEntersTheAccountItMade() = runTest {
        authApi.onRegister = { user(42, it.pseudo) }
        authApi.onLogin = { throw IOException("cut") }

        val cut = repository.register("Lectrice", "lectrice@example.com", "secret")

        authApi.onRegister = { throw refusal(HTTP_CONFLICT, "EMAIL_TAKEN") }
        authApi.onLogin = { loginResponse(user(42, "Lectrice"), TOKEN) }

        val again = repository.register("Lectrice", "lectrice@example.com", "secret")

        assertTrue((cut as ApiResult.Error).isConnectionFailure)
        assertEquals(ApiResult.Success(Unit), again)
        assertEquals(42L, session.userId())
    }

    @Test
    fun aRegistrationOnTheAddressOfAnotherMemberSaysTheAddressIsTaken() = runTest {
        authApi.onRegister = { throw refusal(HTTP_CONFLICT, "EMAIL_TAKEN") }
        authApi.onLogin = { throw refusal(HTTP_UNAUTHORIZED, "INVALID_CREDENTIALS") }

        val result = repository.register("Lectrice", "lectrice@example.com", "secret")

        assertEquals("EMAIL_TAKEN", (result as ApiResult.Error).reason)
        assertEquals(false, session.isAuthenticated.value)
    }

    @Test
    fun aPseudoAlreadyTakenIsNotTriedAsASignIn() = runTest {
        var logins = 0
        authApi.onRegister = { throw refusal(HTTP_CONFLICT, "PSEUDO_TAKEN") }
        authApi.onLogin = {
            logins++
            loginResponse(user(42, "Lectrice"), TOKEN)
        }

        val result = repository.register("Lectrice", "lectrice@example.com", "secret")

        assertEquals("PSEUDO_TAKEN", (result as ApiResult.Error).reason)
        assertEquals(0, logins)
    }

    @Test
    fun aSignInKeepsTheIdOfTheUser() = runTest {
        authApi.onLogin = { loginResponse(user(id = 42, pseudo = "Lectrice"), TOKEN) }

        repository.login("lectrice@example.com", "secret")

        assertEquals(42L, session.userId())
    }

    @Test
    fun aSignOutUnregistersThePhoneWhileTheSessionStillAuthenticates() = runTest {
        session.onAuthenticated(TOKEN, "Lectrice")

        val signedInAtUnregister = mutableListOf<Boolean>()
        val unregistering = AuthRepository(authApi, session) { signedInAtUnregister += session.isAuthenticated.value }

        unregistering.logout()

        assertEquals(listOf(true), signedInAtUnregister)
        assertEquals(false, session.isAuthenticated.value)
    }
}

private fun refusal(status: Int, reason: String) =
    HttpException(Response.error<Unit>(status, """{"code":"$reason","message":"refused"}""".toResponseBody()))
