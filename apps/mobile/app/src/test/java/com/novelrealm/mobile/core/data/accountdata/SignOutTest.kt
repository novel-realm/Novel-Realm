package com.novelrealm.mobile.core.data.accountdata

import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.account.FakeAuthApi
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.session.profile
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val READER = 4L
private const val FRIEND = 5L

/** The sign-out of a member, asked once or again while the server is slow, and cut short by the end of the app. */
class SignOutTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val vault = InMemoryTokenVault()
    private val identity = InMemorySharedPreferences()
    private val notes = ErasureNotes(InMemorySharedPreferences())
    private val authApi = FakeAuthApi()
    private val files by lazy { ProfileFiles(folder.root) }
    private val erased = mutableListOf<Long>()
    private var sharedErasures = 0

    /** The app from a start to its end: only what is on the disk outlives it. */
    private inner class Run(test: TestScope) {
        private val io = UnconfinedTestDispatcher(test.testScheduler)
        val tokens = TokenStore(vault) { identity }.also { endSessionCutShort(it, notes) }
        val session = SessionStore(tokens)
        val stores = AccountStores(own = listOf { erased += it }, shared = listOf { sharedErasures++ })
        val data = LocalAccountData(notes, { files }, stores, session::userId, {}, io)
        val signOut = SignOut(AuthRepository(authApi, session), session, tokens, data, CoroutineScope(io))

        suspend fun opensItsProfile() = data.onProfileOpened(session.account.value.profile)
    }

    private fun TestScope.signedIn() = Run(this).apply { session.onAuthenticated("token", "Lectrice", READER) }

    private fun keepsDataOf(vararg accounts: Long) =
        accounts.forEach { File(folder.root, "reading-$it.db").writeText("library") }

    private fun assertErased(vararg accounts: Long, shared: Int) {
        assertEquals(accounts.toList() to shared, erased to sharedErasures)
        assertEquals(emptySet<Long>(), notes.accounts())
    }

    @Test
    fun aSignOutEndsTheSessionEvenWhenTheServerIsUnreachable() = runTest {
        val run = signedIn()
        authApi.onLogout = { throw IOException("offline") }

        run.signOut.start(removeData = false)

        assertFalse(run.session.isAuthenticated.value)
        assertFalse(run.session.sessionExpired.value)
        assertEquals(emptySet<Long>(), notes.accounts())
    }

    @Test
    fun aRemovalAskedWhileAPlainSignOutWaitsForTheServerEndsTheSessionOnceAndIsKept() = runTest {
        val run = signedIn()
        val answer = CompletableDeferred<Unit>()
        var logouts = 0

        authApi.onLogout = {
            logouts++
            answer.await()
        }

        run.signOut.start(removeData = false)
        run.signOut.start(removeData = true)
        answer.complete(Unit)

        assertEquals(1, logouts)
        assertFalse(run.session.isAuthenticated.value)
        assertEquals(setOf(READER), notes.accounts())
    }

    @Test
    fun aRemovalCutShortWhileItWaitsForTheServerIsFinishedAtTheNextStart() = runTest {
        keepsDataOf(READER)
        authApi.onLogout = { awaitCancellation() }
        signedIn().signOut.start(removeData = true)

        val next = Run(this)
        assertFalse(next.session.isAuthenticated.value)
        assertEquals(null, next.tokens.getToken())
        next.opensItsProfile()

        assertErased(READER, shared = 1)
        assertFalse(Run(this).session.sessionExpired.value)
    }

    @Test
    fun aRemovalCutShortBeforeItsAccountIsNotedIsFinishedAtTheNextStart() = runTest {
        keepsDataOf(READER)
        signedIn().tokens.markEnding()

        Run(this).opensItsProfile()

        assertErased(READER, shared = 1)
    }

    @Test
    fun aRemovalCutShortOnceItsSessionEndedIsFinishedAtTheNextStart() = runTest {
        keepsDataOf(READER)
        signedIn().signOut.start(removeData = true)

        Run(this).opensItsProfile()

        assertErased(READER, shared = 1)
    }

    @Test
    fun aRemovalFinishedAtTheNextStartKeepsTheOtherAccountAndWhatTheyShare() = runTest {
        keepsDataOf(READER, FRIEND)
        signedIn().tokens.markEnding()

        Run(this).opensItsProfile()

        assertErased(READER, shared = 0)
        assertEquals(setOf(FRIEND), files.accounts())
    }

    @Test
    fun aPlainSignOutCutShortErasesNothingLater() = runTest {
        keepsDataOf(READER)
        authApi.onLogout = { awaitCancellation() }
        signedIn().signOut.start(removeData = false)

        val next = Run(this)
        assertTrue(next.session.isAuthenticated.value)
        next.opensItsProfile()
        next.session.onLoggedOut()
        next.opensItsProfile()

        assertErased(shared = 0)
        assertEquals(setOf(READER), files.accounts())
    }

    @Test
    fun aMemberWhoSignsInAgainAfterARemovalKeepsWhatTheyDoNext() = runTest {
        keepsDataOf(READER)

        val run = signedIn()

        run.signOut.start(removeData = true)
        run.opensItsProfile()

        keepsDataOf(READER)
        run.session.onAuthenticated("token", "Lectrice", READER)
        Run(this).opensItsProfile()

        assertErased(READER, shared = 1)
        assertEquals(setOf(READER), files.accounts())
    }
}
