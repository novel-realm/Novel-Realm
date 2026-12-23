package com.novelrealm.mobile.feature.account.signout

import androidx.lifecycle.ViewModelStore
import com.novelrealm.mobile.core.data.account.AuthRepository
import com.novelrealm.mobile.core.data.account.FakeAuthApi
import com.novelrealm.mobile.core.data.accountdata.AccountStores
import com.novelrealm.mobile.core.data.accountdata.ErasureNotes
import com.novelrealm.mobile.core.data.accountdata.LocalAccountData
import com.novelrealm.mobile.core.data.accountdata.SignOut
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.data.synccover.CoverTransfer
import com.novelrealm.mobile.core.data.synccover.CustomCovers
import com.novelrealm.mobile.core.data.synccover.FakeCoverApi
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.core.data.syncrun.FakeSyncServer
import com.novelrealm.mobile.core.data.syncrun.SITE
import com.novelrealm.mobile.core.data.syncrun.SyncDevice
import com.novelrealm.mobile.core.data.syncschedule.RecordedSyncWork
import com.novelrealm.mobile.core.data.syncschedule.SyncHooks
import com.novelrealm.mobile.core.data.syncschedule.SyncScheduler
import com.novelrealm.mobile.core.data.syncstatus.SyncStatusRepository
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val MEMBER = 7L

/** The sign-out of plan 2.12 while changes wait: the member tries again rather than leaving them behind. */
class SignOutViewModelTest {

    @get:Rule
    val main = MainDispatcherRule()

    private val notes = ErasureNotes(InMemorySharedPreferences())
    private val authApi = FakeAuthApi()
    private val coverApi = FakeCoverApi()
    private val covers = CustomCovers(CoverCache { Files.createTempDirectory("covers").toFile() })
    private val tokens = TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() }
    private val session = SessionStore(tokens)
        .apply { onAuthenticated("token", "Lectrice", MEMBER) }

    /** The phone of the member and of a friend, whose data nothing erases here. */
    private val accountData by lazy {
        val files = ProfileFiles(Files.createTempDirectory("profiles").toFile().also { folder ->
            listOf(MEMBER, MEMBER + 1).forEach { File(folder, "reading-$it.db").createNewFile() }
        })

        LocalAccountData(notes, { files }, AccountStores(emptyList(), emptyList()), { MEMBER }, {}, main.dispatcher)
    }

    @Test
    fun aRetryAfterTheChangesFailedToLeaveSignsOutOnceTheyReachedTheServer() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val model = newModel(phone)

        phone.addNovel()
        server.loseNextAnswer = true
        model.onAction(SignOutAction.Start(removeData = false))
        advanceUntilIdle()

        val asked = model.uiState.value

        model.onAction(SignOutAction.Retry)
        advanceUntilIdle()

        assertEquals(listOf(true, false), listOf(asked.asking, asked.done))
        assertEquals(listOf(false, true, 0L), listOf(model.uiState.value.asking, model.uiState.value.done,
            model.uiState.value.pending))
        assertFalse(session.isAuthenticated.value)
        assertEquals(emptySet<Long>(), notes.accounts())
    }

    @Test
    fun removingThePhonesDataNotesTheAccountOnceTheMemberConfirmedAndSaysWhetherItIsAlone() = runTest {
        val model = newModel(SyncDevice.open(FakeSyncServer()))

        model.onAction(SignOutAction.Start(removeData = true))
        advanceUntilIdle()

        assertEquals(listOf(true, false, false), with(model.uiState.value) { listOf(asking, alone, waiting) })
        assertEquals(emptySet<Long>(), notes.accounts())

        model.onAction(SignOutAction.Confirm)
        advanceUntilIdle()

        assertEquals(setOf(MEMBER), notes.accounts())
        assertTrue(model.uiState.value.waiting)
        assertFalse(session.isAuthenticated.value)
    }

    @Test
    fun changesTheServerRefusedAreCountedBeforeTheyAreErasedAndHoldNoOtherSignOut() = runTest {
        val phone = SyncDevice.open(FakeSyncServer().apply { refusedSources += SITE })
        val model = newModel(phone)

        phone.addNovel()
        model.onAction(SignOutAction.Start(removeData = true))
        advanceUntilIdle()

        assertEquals(true to 1L, with(model.uiState.value) { asking to pending })

        model.onAction(SignOutAction.Dismiss)
        model.onAction(SignOutAction.Start(removeData = false))
        advanceUntilIdle()

        assertEquals(false to true, with(model.uiState.value) { asking to done })
    }

    @Test
    fun aConfirmedSignOutGoesToItsEndOnceTheMemberLeftTheApp() = runTest {
        val answer = CompletableDeferred<Unit>()
        val model = newModel(SyncDevice.open(FakeSyncServer()))

        authApi.onLogout = { answer.await() }
        model.onAction(SignOutAction.Start(removeData = true))
        advanceUntilIdle()
        model.onAction(SignOutAction.Confirm)
        advanceUntilIdle()
        assertTrue(session.isAuthenticated.value)

        ViewModelStore().apply { put("sign-out", model) }.clear()
        answer.complete(Unit)
        advanceUntilIdle()

        assertFalse(session.isAuthenticated.value)
        assertEquals(setOf(MEMBER), notes.accounts())
    }

    @Test
    fun aMemberWhoLeavesTheWaitForTheServerStaysSignedIn() = runTest {
        val answer = CompletableDeferred<Unit>()
        val server = FakeSyncServer().apply { beforeAnswer = { answer.await() } }
        val model = newModel(SyncDevice.open(server))

        model.onAction(SignOutAction.Start(removeData = false))
        assertTrue(model.uiState.value.waiting)

        model.onAction(SignOutAction.Dismiss)
        answer.complete(Unit)
        advanceUntilIdle()

        assertEquals(SignOutUiState(), model.uiState.value)
        assertTrue(session.isAuthenticated.value)
    }

    @Test
    fun theImageOfACoverChosenHereReachesTheServerBeforeTheSignOut() = runTest {
        val phone = SyncDevice.open(FakeSyncServer())
        val model = newModel(phone)
        val sha256 = chooseCover(phone)

        model.onAction(SignOutAction.Start(removeData = false))
        advanceUntilIdle()

        assertEquals(setOf(sha256), coverApi.stored.keys)
        assertTrue(model.uiState.value.done)
    }

    @Test
    fun removingThePhonesDataCountsTheCoverWhoseImageWouldBeLost() = runTest {
        val phone = SyncDevice.open(FakeSyncServer())
        val model = newModel(phone)

        chooseCover(phone)
        coverApi.unreachable = true
        model.onAction(SignOutAction.Start(removeData = true))
        advanceUntilIdle()

        assertEquals(0L, phone.pending())
        assertEquals(1L, model.uiState.value.pending)
    }

    @Test
    fun aCoverNeitherWhoseNovelNorWhoseImageLeftCountsOnce() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val model = newModel(phone)

        chooseCover(phone)
        coverApi.unreachable = true
        server.loseNextAnswer = true
        model.onAction(SignOutAction.Start(removeData = false))
        advanceUntilIdle()

        assertEquals(phone.pending(), model.uiState.value.pending)
    }

    /** Gives a novel of [phone] a cover chosen there, and returns the hash of its image. */
    private suspend fun chooseCover(phone: SyncDevice): String {
        val novel = phone.addNovel()
        val sha256 = covers.store(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 4, 2))

        NovelRepository(phone.fixture.handler).update(NovelUpdate(novel.id) { customCover = sha256 })

        return sha256
    }

    private fun TestScope.newModel(phone: SyncDevice) = SignOutViewModel(status(phone), accountData,
        SignOut(AuthRepository(authApi, session), session, tokens, accountData, this))

    private fun TestScope.status(phone: SyncDevice): SyncStatusRepository {
        val fixture = phone.fixture
        val scheduler = SyncScheduler(RecordedSyncWork(), phone.loop, fixture.handler, backgroundScope,
            object : SyncHooks {})

        return SyncStatusRepository(fixture.handler, phone.loop, scheduler,
            CoverTransfer(coverApi, covers, fixture.handler, main.dispatcher))
    }
}
