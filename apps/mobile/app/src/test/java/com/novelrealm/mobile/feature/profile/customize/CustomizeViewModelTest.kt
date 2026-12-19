package com.novelrealm.mobile.feature.profile.customize

import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class CustomizeViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()
    private val reader = user(MEMBER_ID, "Mira")
    private val account = FakeProfileApi().apply { onMe = { reader } }
    private val fixture = MemberApiFixture()
    private var offline = false
    private var server = SocialPreferencesResponse(accent = "azure", pinnedPostId = null, privateProfile = false,
        shareLibrary = true, sharedShelfIds = emptyList(), showComments = true, showStats = false,
        showcaseNovelIds = emptyList(), spoilers = SpoilerMode.READING)
    private val profiles = object : MemberProfileApi by unusedApi() {
        override suspend fun profile(id: Long, preview: Boolean?) =
            checkNotNull(fixture.members.profile(id, preview == true).dataOrNull())

        override suspend fun preferences(): SocialPreferencesResponse {
            if (offline) throw IOException("offline")

            return server
        }

        override suspend fun updatePreferences(socialPreferencesRequest: SocialPreferencesRequest):
            SocialPreferencesResponse {
            server = server.copy(showComments = checkNotNull(socialPreferencesRequest.showComments))

            return server
        }
    }

    private fun editor(drafts: LocalDraftStore) =
        CustomizeViewModel(MemberRepository(profiles, unusedApi()), userRepository(account), drafts.open())

    @Test
    fun retryAfterOnlyTheAccountFailedRecoversTheUnseenDraftAndFreshDefaults() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { MEMBER_ID }
        val before = editor(drafts)
        before.onAction(CustomizeAction.Load)
        runCurrent()
        before.onAction(CustomizeAction.ShowComments(false))
        account.onMe = { throw IOException("account unavailable") }

        val after = editor(drafts)
        after.onAction(CustomizeAction.Load)
        runCurrent()
        assertTrue(after.uiState.value.loadFailed)
        assertNull(after.uiState.value.draft)

        server = server.copy(accent = "violet")
        account.onMe = { reader }
        after.onAction(CustomizeAction.Load)
        runCurrent()
        assertFalse(after.uiState.value.loadFailed)
        assertEquals("violet", after.uiState.value.draft?.accent)
        assertEquals(SocialPreferencesRequest(showComments = false), after.uiState.value.changes)
    }

    @Test
    fun restoredVisibilityChangesNeverReapplyASettingThatAlreadyReachedTheServer() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { MEMBER_ID }

        fun reopen() = editor(drafts).also {
            it.onAction(CustomizeAction.Load)
            runCurrent()
        }

        val page = reopen()
        page.onAction(CustomizeAction.ShareLibrary(false))
        page.onAction(CustomizeAction.ShowComments(false))

        server = server.copy(shareLibrary = false)
        assertEquals(SocialPreferencesRequest(showComments = false), reopen().uiState.value.changes)

        server = server.copy(shareLibrary = true)
        assertEquals(SocialPreferencesRequest(showComments = false), reopen().uiState.value.changes)

        server = server.copy(showComments = false)
        assertFalse(reopen().uiState.value.dirty)

        server = server.copy(showComments = true)
        assertEquals(true, reopen().uiState.value.draft?.showComments)
    }

    @Test
    fun retryKeepsChangesMadeDuringAnOutageAndDoesNotRestoreThemAfterSaving() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { MEMBER_ID }
        val page = editor(drafts)
        page.onAction(CustomizeAction.Load)
        runCurrent()
        offline = true
        page.onAction(CustomizeAction.Load)
        runCurrent()
        assertTrue(page.uiState.value.loadFailed)
        page.onAction(CustomizeAction.ShowComments(false))

        offline = false
        page.onAction(CustomizeAction.Load)
        runCurrent()
        assertNull(page.uiState.value.error)
        assertEquals(false, page.uiState.value.draft?.showComments)
        page.onAction(CustomizeAction.Save)
        runCurrent()
        assertTrue(page.uiState.value.saved)
        assertFalse(server.showComments)

        server = server.copy(showComments = true)

        val reopened = editor(drafts)
        reopened.onAction(CustomizeAction.Load)
        runCurrent()
        assertEquals(true, reopened.uiState.value.draft?.showComments)
        assertFalse(reopened.uiState.value.dirty)
    }
}
