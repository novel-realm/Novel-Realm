package com.novelrealm.mobile.core.data.session

import com.novelrealm.mobile.core.network.ACCOUNT_DELETED_REASON
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val TOKEN = "header.payload.signature"
private const val PSEUDO = "Lectrice"

class SessionStoreTest {

    private lateinit var tokenStore: TokenStore
    private var endedSessions = 0
    private val started = mutableListOf<String>()
    private val deleted = mutableListOf<String>()
    private val sessionsEndedAtDeletion = mutableListOf<Int>()

    /** A holder of what belongs to the account, which counts what the session tells it. */
    private val holder = object : SessionScoped {
        override fun onSessionEnded() {
            endedSessions++
        }

        override fun onSessionStarted(account: AccountKey) {
            started += account.name
        }

        override fun onAccountDeleted(account: AccountKey) {
            deleted += account.name
            sessionsEndedAtDeletion += endedSessions
        }
    }

    @Before
    fun setUp() {
        val storage = InMemorySharedPreferences()
        tokenStore = TokenStore(InMemoryTokenVault()) { storage }
        endedSessions = 0
    }

    @Test
    fun aStoredTokenOpensTheSessionAtLaunch() {
        tokenStore.saveSession(TOKEN, PSEUDO)

        val session = newSession()

        assertTrue(session.isAuthenticated.value)
        assertEquals(PSEUDO, session.pseudo.value)
    }

    @Test
    fun authenticatingStoresTheTokenAndClearsAnExpiry() {
        val session = signedInSession()
        session.onUnauthorized()

        session.onAuthenticated(TOKEN, PSEUDO)

        assertTrue(session.isAuthenticated.value)
        assertFalse(session.sessionExpired.value)
        assertEquals(TOKEN, tokenStore.getToken())
        assertEquals(PSEUDO, session.pseudo.value)
    }

    @Test
    fun anUnauthorizedCallEndsTheSessionAndFlagsTheExpiry() {
        val session = signedInSession()

        session.onUnauthorized()

        assertFalse(session.isAuthenticated.value)
        assertTrue(session.sessionExpired.value)
        assertNull(tokenStore.getToken())
        assertNull(session.pseudo.value)
        assertEquals(1, endedSessions)
    }

    @Test
    fun unauthorizedCallsAfterTheFirstChangeNothing() {
        val session = signedInSession()
        session.onUnauthorized()
        session.acknowledgeExpiry()

        session.onUnauthorized()

        assertFalse(session.sessionExpired.value)
        assertEquals(1, endedSessions)
    }

    @Test
    fun loggingOutEndsTheSessionWithoutAnExpiry() {
        val session = signedInSession()

        session.onLoggedOut()

        assertFalse(session.isAuthenticated.value)
        assertFalse(session.sessionExpired.value)
        assertFalse(tokenStore.hasToken())
        assertEquals(1, endedSessions)
    }

    @Test
    fun theIdOfTheUserLastsAsLongAsTheSession() {
        val session = newSession()
        session.onAuthenticated(TOKEN, PSEUDO, userId = 7)

        assertEquals(7L, newSession().userId())

        session.onLoggedOut()

        assertNull(session.userId())
    }

    @Test
    fun aSessionWhoseTokenWasLostEndsAsExpiredOnceRestored() {
        val identity = InMemorySharedPreferences()
        TokenStore(InMemoryTokenVault()) { identity }.saveSession(TOKEN, PSEUDO)

        val tokens = TokenStore(InMemoryTokenVault()) { identity }
        val session = SessionStore(tokens)
        assertTrue(session.isAuthenticated.value)

        session.restore()

        assertFalse(session.isAuthenticated.value)
        assertTrue(session.sessionExpired.value)
    }

    @Test
    fun restoringASessionWithItsTokenKeepsIt() {
        val session = signedInSession()

        session.restore()

        assertTrue(session.isAuthenticated.value)
        assertEquals(0, endedSessions)
    }

    @Test
    fun aRegisteredHolderHearsEachAccountSignInAndBothEndsOfASession() {
        val session = newSession()

        session.onAuthenticated(TOKEN, PSEUDO, userId = 7)
        session.onLoggedOut()
        session.onAuthenticated(TOKEN, "Autre", userId = 8)
        session.onUnauthorized()

        assertEquals(listOf("7", "8"), started)
        assertEquals(2, endedSessions)
        assertNull(session.account.value)
    }

    @Test
    fun aHolderRegisteredWhileSignedInHearsTheAccountAtOnce() {
        tokenStore.saveSession(TOKEN, PSEUDO)
        tokenStore.saveUserId(7)

        SessionStore(tokenStore).register(holder)

        assertEquals(listOf("7"), started)
    }

    @Test
    fun aSessionOpenedBeforeTheIdWasKeptGoesByItsPseudoWhichTheIdThenNamesAsItsAlias() {
        tokenStore.saveSession(TOKEN, "Léa B")

        val session = SessionStore(tokenStore)
        val byPseudo = session.account.value

        session.onAuthenticated(TOKEN, "Léa B", userId = 7)

        assertEquals("pseudo-L%C3%A9a+B", byPseudo?.name)
        assertEquals(AccountKey("7", "pseudo-L%C3%A9a+B"), session.account.value)
        assertEquals("pseudo-L%C3%A9a+B", session.account.value?.alias)
    }

    @Test
    fun deletingTheAccountNamesItWhileItsSessionIsStillOpenThenEndsIt() {
        val session = newSession()

        session.onAuthenticated(TOKEN, PSEUDO, userId = 7)
        session.onAccountDeleted()

        assertEquals(1, endedSessions)
        assertEquals(listOf("7") to listOf(0), deleted to sessionsEndedAtDeletion)
        assertFalse(session.isAuthenticated.value)
        assertTrue(session.sessionExpired.value && session.accountDeleted.value)
    }

    @Test
    fun anAccountDeletedAfterACallAnswered401StillNamesTheDeletedAccount() {
        val session = newSession()

        session.onAuthenticated(TOKEN, PSEUDO, userId = 7)

        val account = session.account.value

        session.onUnauthorized()
        session.onAccountDeleted(account)

        assertEquals(listOf("7"), deleted)
        assertTrue(session.accountDeleted.value)
    }

    @Test
    fun aRefusalThatSaysTheAccountWasDeletedEndsTheSessionAndForgetsTheAccount() {
        val session = newSession()

        session.onAuthenticated(TOKEN, PSEUDO, userId = 7)
        session.onUnauthorized(ACCOUNT_DELETED_REASON)
        session.onUnauthorized(ACCOUNT_DELETED_REASON)

        assertEquals(listOf(0), sessionsEndedAtDeletion)
        assertEquals(1, endedSessions)
        assertEquals(listOf("7"), deleted)
        assertTrue(session.sessionExpired.value)
        assertTrue(session.accountDeleted.value)
        assertFalse(session.isAuthenticated.value)
    }

    @Test
    fun anOrdinaryRefusalKeepsWhatTheDeviceHoldsOfTheAccount() {
        val session = newSession()

        session.onAuthenticated(TOKEN, PSEUDO, userId = 7)
        session.onUnauthorized("AUTHENTICATION_REQUIRED")

        assertEquals(emptyList<String>(), deleted)
        assertFalse(session.accountDeleted.value)

        session.onAuthenticated(TOKEN, PSEUDO, userId = 7)
        session.onUnauthorized(ACCOUNT_DELETED_REASON)
        session.acknowledgeExpiry()

        assertFalse(session.accountDeleted.value)
    }

    private fun newSession() = SessionStore(tokenStore).apply { register(holder) }

    private fun signedInSession() = newSession().apply { onAuthenticated(TOKEN, PSEUDO) }
}
