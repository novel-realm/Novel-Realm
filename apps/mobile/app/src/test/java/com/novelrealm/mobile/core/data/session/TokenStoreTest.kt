package com.novelrealm.mobile.core.data.session

import com.novelrealm.mobile.core.network.AuthInterceptor
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val TOKEN = "header.payload.signature"
private const val PSEUDO = "Lectrice"

class TokenStoreTest {

    private val vault = InMemoryTokenVault()
    private val identity = InMemorySharedPreferences()

    private fun newStore() = TokenStore(vault) { identity }

    @Test
    fun theSignedInMemberIsKnownWithoutOpeningTheVault() {
        newStore().apply { saveSession(TOKEN, PSEUDO); saveUserId(7) }

        val reads = vault.reads
        val store = newStore()

        assertTrue(store.isSignedIn())
        assertEquals(PSEUDO, store.getPseudo())
        assertEquals(7L, store.getUserId())
        assertEquals(reads, vault.reads)
    }

    @Test
    fun anEmptyVaultMeansNobodyIsSignedIn() {
        val store = newStore()

        assertFalse(store.isSignedIn())
        assertNull(store.getUserId())
        assertFalse(store.hasToken())
    }

    @Test
    fun theTokenIsReadFromTheVaultOnceThenServedFromMemory() {
        newStore().saveSession(TOKEN, PSEUDO)

        val store = newStore()

        store.getToken()
        vault.write("changed.elsewhere")

        assertEquals(TOKEN, store.getToken())
    }

    @Test
    fun anAdoptedTokenReplacesTheOneInMemoryAndInTheVault() {
        val store = newStore().apply { saveSession(TOKEN, PSEUDO) }

        store.adoptToken(TOKEN, "refreshed.token")

        assertEquals("refreshed.token", store.getToken())
        assertEquals("refreshed.token", newStore().getToken())
        assertEquals(PSEUDO, store.getPseudo())
    }

    @Test
    fun aTokenRefreshedForAFormerSessionNeverReplacesTheOneOfTheNext() {
        val store = newStore().apply { saveSession(TOKEN, PSEUDO); saveUserId(7) }

        answerRefreshedAfter(store) {
            store.clear()
            store.saveSession("friend.token", "Ami")
        }

        assertEquals("friend.token", store.getToken())
        assertEquals("friend.token", newStore().getToken())
    }

    @Test
    fun aTokenRefreshedAfterASignOutNeverComesBackToTheVault() {
        val store = newStore().apply { saveSession(TOKEN, PSEUDO); saveUserId(7) }

        answerRefreshedAfter(store) { store.clear() }

        assertNull(store.getToken())
        assertNull(vault.read())
    }

    /** A call that left with the token of [store] is answered with a renewed one, [meanwhile] done on the way. */
    private fun answerRefreshedAfter(store: TokenStore, meanwhile: () -> Unit) {
        val server = Interceptor { chain ->
            meanwhile()

            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .header(AuthInterceptor.REFRESHED_TOKEN_HEADER, "refreshed.token").body("".toResponseBody()).build()
        }

        OkHttpClient.Builder()
            .addInterceptor(AuthInterceptor(store::getToken, store::adoptToken) {})
            .addInterceptor(server)
            .build()
            .newCall(Request.Builder().url("http://localhost/api/novels").build()).execute().close()
    }

    @Test
    fun clearingForgetsTheTokenAndWhoWasSignedIn() {
        val store = newStore().apply { saveSession(TOKEN, PSEUDO); saveUserId(7) }

        store.clear()

        assertNull(store.getToken())
        assertFalse(newStore().isSignedIn())
        assertNull(newStore().getUserId())
    }

    @Test
    fun aSessionToEndIsKnownAtTheNextStartUntilItEnds() {
        newStore().apply { saveSession(TOKEN, PSEUDO); saveUserId(7) }
        assertFalse(newStore().isEnding)

        newStore().markEnding()
        assertTrue(newStore().isEnding)

        newStore().clear()
        assertFalse(newStore().isEnding)
    }

    @Test
    fun aSessionOpenedAfterOneToEndIsNotToEnd() {
        newStore().apply { saveSession(TOKEN, PSEUDO); markEnding() }

        newStore().saveSession("friend.token", "Ami")

        assertFalse(newStore().isEnding)
    }

    @Test
    fun aPhoneSignedOutHasNoSessionToEnd() {
        newStore().markEnding()
        newStore().saveSession(TOKEN, PSEUDO)

        assertFalse(newStore().isEnding)
    }

    @Test
    fun aSignedOutLaunchNeverOpensTheVault() {
        newStore().apply { saveSession(TOKEN, PSEUDO) }.clear()

        val reads = vault.reads

        assertFalse(newStore().isSignedIn())
        assertEquals(reads, vault.reads)
    }
}
