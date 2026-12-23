package com.novelrealm.mobile.core.data.accountdata

import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import java.io.IOException
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val READER = 4L
private const val FRIEND = 5L

/** A phone that keeps data of the reader and of a friend, over several starts of the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class LocalAccountDataTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val notes = InMemorySharedPreferences()
    private val files by lazy { ProfileFiles(folder.root) }
    private val erased = mutableListOf<Long>()
    private var sharedErasures = 0
    private var signedIn: Long? = null
    private var open: ProfileKey? = null
    private var failing = false

    private fun keepsDataOf(vararg accounts: Long) = accounts.forEach { id ->
        listOf("", "-wal").forEach { File(folder.root, "reading-$id.db$it").writeText("library") }
    }

    /** The app as it starts: what is only in memory is gone. */
    private fun TestScope.start(): LocalAccountData {
        val stores = AccountStores(
            own = listOf { id ->
                if (failing) throw IOException("disk")

                erased += id
            },
            shared = listOf { sharedErasures++ },
        )

        return LocalAccountData(ErasureNotes(notes), { files }, stores, { signedIn },
            { block -> backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { block(open) } },
            UnconfinedTestDispatcher(testScheduler))
    }

    private suspend fun LocalAccountData.opens(profile: ProfileKey) {
        open = profile
        onProfileOpened(profile)
    }

    @Test
    fun aSignOutThatRemovesTheDataErasesTheAccountOnceItsDatabaseClosed() = runTest {
        keepsDataOf(READER)
        signedIn = READER

        val data = start()

        data.opens(ProfileKey.Account(READER))
        data.eraseAfterSignOut()
        assertTrue(files.exists(ProfileKey.Account(READER)))

        signedIn = null
        data.opens(ProfileKey.Local)

        assertEquals(emptyList<String>(), folder.root.list().orEmpty().toList())
        assertEquals(listOf(READER) to 1, erased to sharedErasures)
    }

    @Test
    fun whatTheAccountsShareStaysWhileAnotherOneHasDataOnThePhone() = runTest {
        keepsDataOf(READER, FRIEND)
        signedIn = FRIEND

        val data = start()

        assertFalse(data.isAlone())
        data.eraseAfterSignOut()
        signedIn = null
        data.opens(ProfileKey.Local)

        assertEquals(setOf(READER), files.accounts())
        assertEquals(listOf(FRIEND) to 0, erased to sharedErasures)

        signedIn = READER
        assertTrue(data.isAlone())
    }

    @Test
    fun anErasureCutShortGoesOnAtTheNextStart() = runTest {
        keepsDataOf(READER)
        signedIn = READER
        start().eraseAfterSignOut()

        signedIn = null
        failing = true
        start().opens(ProfileKey.Local)
        assertEquals(emptyList<Long>(), erased)

        failing = false
        start().opens(ProfileKey.Local)
        assertEquals(listOf(READER) to 1, erased to sharedErasures)

        start().opens(ProfileKey.Local)
        assertEquals(listOf(READER), erased)
    }

    @Test
    fun aSignOutThatDidNotHappenErasesNothingEvenOnceTheSessionExpires() = runTest {
        keepsDataOf(READER)
        signedIn = READER
        start().eraseAfterSignOut()

        val nextStart = start()

        nextStart.opens(ProfileKey.Account(READER))
        signedIn = null
        nextStart.opens(ProfileKey.Local)

        assertTrue(files.exists(ProfileKey.Account(READER)))
        assertEquals(emptyList<Long>(), erased)
    }

    @Test
    fun aMemberBackAfterAnErasureThatFailedKeepsTheirDataAtTheNextPlainSignOut() = runTest {
        keepsDataOf(READER)
        signedIn = READER

        val data = start()

        data.opens(ProfileKey.Account(READER))
        data.eraseAfterSignOut()
        signedIn = null
        failing = true
        data.opens(ProfileKey.Local)

        failing = false
        keepsDataOf(READER)
        signedIn = READER
        data.opens(ProfileKey.Account(READER))
        signedIn = null
        data.opens(ProfileKey.Local)

        assertTrue(files.exists(ProfileKey.Account(READER)))
        assertEquals(emptyList<Long>(), erased)
    }

    @Test
    fun anAccountDeletedAfterItsSessionEndedIsErasedAtOnce() = runTest {
        keepsDataOf(READER, FRIEND)

        val data = start()

        data.opens(ProfileKey.Local)
        data.onAccountDeleted(AccountKey(READER.toString()))

        assertEquals(setOf(FRIEND), files.accounts())
        assertEquals(listOf(READER) to 0, erased to sharedErasures)
    }

    @Test
    fun anAccountDeletedWhileItIsOpenWaitsForItsDatabaseToClose() = runTest {
        keepsDataOf(READER)
        signedIn = READER

        val data = start()

        data.opens(ProfileKey.Account(READER))
        data.onAccountDeleted(AccountKey(READER.toString()))
        assertEquals(emptyList<Long>(), erased)

        signedIn = null
        data.opens(ProfileKey.Local)
        assertEquals(listOf(READER), erased)
    }

    @Test
    fun aDeletedAccountTakesWhatTheAccountsShareWhenItWasAlone() = runTest {
        keepsDataOf(READER)
        signedIn = READER

        val data = start()

        data.opens(ProfileKey.Account(READER))
        data.onAccountDeleted(AccountKey(READER.toString()))
        signedIn = null
        data.opens(ProfileKey.Local)

        assertEquals(emptySet<Long>(), files.accounts())
        assertEquals(listOf(READER) to 1, erased to sharedErasures)
    }

    @Test
    fun anAccountFoundDeletedWhileItSignsOutStillTakesWhatTheMemberAskedToRemove() = runTest {
        keepsDataOf(READER)
        signedIn = READER

        val data = start()

        data.opens(ProfileKey.Account(READER))
        data.eraseAfterSignOut()
        data.onAccountDeleted(AccountKey(READER.toString()))
        signedIn = null
        data.opens(ProfileKey.Local)

        assertEquals(listOf(READER) to 1, erased to sharedErasures)
    }
}
