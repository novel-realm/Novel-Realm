package com.novelrealm.mobile.core.data.accountdata

import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.account.FakeAuthApi
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val READER = 4L

/** The sign-out of a member, asked once or again while the server is slow to answer. */
class SignOutTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val notes = ErasureNotes(InMemorySharedPreferences())
    private val authApi = FakeAuthApi()
    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
        .apply { onAuthenticated("token", "Lectrice", READER) }

    private fun TestScope.signOut(): SignOut {
        val io = UnconfinedTestDispatcher(testScheduler)
        val data = LocalAccountData(notes, { ProfileFiles(folder.root) }, AccountStores(emptyList(), emptyList()),
            session::userId, {}, io)

        return SignOut(AuthRepository(authApi, session), session, data, this)
    }

    @Test
    fun aSignOutEndsTheSessionEvenWhenTheServerIsUnreachable() = runTest {
        authApi.onLogout = { throw IOException("offline") }

        signOut().start(removeData = false)
        testScheduler.advanceUntilIdle()

        assertFalse(session.isAuthenticated.value)
        assertFalse(session.sessionExpired.value)
        assertEquals(emptySet<Long>(), notes.accounts())
    }

    @Test
    fun aRemovalAskedWhileAPlainSignOutWaitsForTheServerEndsTheSessionOnceAndIsKept() = runTest {
        val answer = CompletableDeferred<Unit>()
        var logouts = 0
        val signOut = signOut()

        authApi.onLogout = {
            logouts++
            answer.await()
        }

        signOut.start(removeData = false)
        testScheduler.advanceUntilIdle()
        signOut.start(removeData = true)
        testScheduler.advanceUntilIdle()
        answer.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(1, logouts)
        assertFalse(session.isAuthenticated.value)
        assertEquals(setOf(READER), notes.accounts())
    }
}
