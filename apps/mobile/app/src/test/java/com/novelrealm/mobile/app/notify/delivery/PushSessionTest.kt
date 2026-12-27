package com.novelrealm.mobile.app.notify.delivery

import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.notification.ALL_CHANNELS_ON
import com.novelrealm.mobile.core.data.notification.FakePushDeviceApi
import com.novelrealm.mobile.core.data.notification.FakePushTokenSource
import com.novelrealm.mobile.core.data.notification.PushDeviceRepository
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.notification.PushTokenSource
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val TOKEN = "header.payload.signature"

class PushSessionTest {

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val api = FakePushDeviceApi()
    private val tokens = FakePushTokenSource()
    private val devices = PushDeviceRepository(api, tokens, PushStore(InMemorySharedPreferences()), appVersion = "dev")
    private var channels = ALL_CHANNELS_ON
    private val sessionChanges = mutableListOf<Boolean>()
    private val pushSession = PushSession(session, devices, { channels }, { sessionChanges += it }) {}

    @Test
    fun deviceRegistrationWaitsForTheInboxBaselineOnEveryEntryPoint() = runTest {
        val registeredBeforePreparation = mutableListOf<Int>()
        val registration = PushSession(session, devices, { channels }, {}) {
            registeredBeforePreparation += api.registered.size
        }

        session.onAuthenticated(TOKEN, "Reader", userId = 7)

        start(this, registration)
        tokens.token = "next"
        registration.onNewToken()
        channels = channels.copy(disabled = setOf(NoticeKind.DIRECT_MESSAGE))
        registration.onAppVisible()

        assertEquals(listOf(0, 1, 2), registeredBeforePreparation)
        assertEquals(3, api.registered.size)
    }

    @Test
    fun aSlowTokenDoesNotLeaveTheFirstMembersNotificationsUpAfterSignOut() = runTest {
        val waiting = CompletableDeferred<String>()
        val source = object : PushTokenSource by tokens {
            override suspend fun token() = waiting.await()
        }

        val store = PushStore(InMemorySharedPreferences())
        val devices = PushDeviceRepository(api, source, store, appVersion = "dev")
        val delayed = PushSession(session, devices, { channels }, { sessionChanges += it }) {}
        store.recordSeq(42)
        session.onAuthenticated(TOKEN, "Alice", userId = 7)
        start(this, delayed)

        session.onLoggedOut()
        assertEquals(listOf(true, false), sessionChanges)
        assertNull(store.highestSeq.value)

        session.onAuthenticated(TOKEN, "Bob", userId = 8)
        waiting.complete("token-2")

        assertEquals(listOf(true, false, true), sessionChanges)
        assertEquals(1, api.registered.size)
    }

    @Test
    fun aSignInRegistersThePhoneAndASignOutDeletesItsToken() = runTest {
        start(this)

        session.onAuthenticated(TOKEN, "Lectrice")
        session.onLoggedOut()

        assertEquals(1, api.registered.size)
        assertEquals(1, tokens.deletions)
        assertEquals(listOf(false, true, false), sessionChanges)
    }

    @Test
    fun anExpiredSessionDeletesTheTokenToo() = runTest {
        session.onAuthenticated(TOKEN, "Lectrice")
        start(this)

        session.onUnauthorized()

        assertEquals(1, tokens.deletions)
    }

    @Test
    fun aNewTokenIsRegisteredOnlyWhileSignedIn() = runTest {
        pushSession.onNewToken()
        session.onAuthenticated(TOKEN, "Lectrice")
        tokens.token = "token-2"
        pushSession.onNewToken()

        assertEquals(listOf("token-2"), api.registered.map { it.token })
    }

    @Test
    fun aReturnToTheAppTellsTheServerOfAChannelTurnedOff() = runTest {
        session.onAuthenticated(TOKEN, "Lectrice")
        start(this)

        pushSession.onAppVisible()
        channels = ALL_CHANNELS_ON.copy(disabled = setOf(NoticeKind.REACTION))
        pushSession.onAppVisible()

        assertEquals(listOf(true, false), api.registered.map { it.reactionsEnabled })
    }

    /** Collects the session at once, in the background of the test. */
    private fun start(test: TestScope, registration: PushSession = pushSession) {
        val dispatcher = UnconfinedTestDispatcher(test.testScheduler)

        registration.start(CoroutineScope(test.backgroundScope.coroutineContext + dispatcher))
    }
}
