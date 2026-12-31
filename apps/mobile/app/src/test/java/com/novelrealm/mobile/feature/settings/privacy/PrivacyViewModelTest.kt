package com.novelrealm.mobile.feature.settings.privacy

import com.novelrealm.client.api.MemberProfileApi
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.client.model.SpoilerMode
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.SharedShelves
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.data.communitypick.shelf
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

private const val SHELF = 4L

class PrivacyViewModelTest {
    @get:Rule val mainDispatcherRule = MainDispatcherRule()

    private val users = userRepository(profileApi = FakeProfileApi().apply { onMe = { user(31, "River") } })
    private val initial = SocialPreferencesResponse(privateProfile = false, shareLibrary = false,
        sharedShelfIds = emptyList(), showcaseNovelIds = listOf(12L), showComments = false, showStats = false,
        accent = null, pinnedPostId = null, spoilers = SpoilerMode.READING)

    private fun members(handle: suspend (SocialPreferencesRequest?) -> SocialPreferencesResponse): MemberRepository {
        val profiles = object : MemberProfileApi by unusedApi<MemberProfileApi>() {
            override suspend fun preferences() = handle(null)

            override suspend fun updatePreferences(socialPreferencesRequest: SocialPreferencesRequest) =
                handle(socialPreferencesRequest)
        }

        return MemberRepository(profiles, unusedApi())
    }

    /** The shelves of an empty phone, whose sync [flush] is counted. */
    private suspend fun shelves(fixture: DatabaseFixture? = null, flush: suspend () -> Unit = {}): SharedShelves {
        val database = fixture ?: DatabaseFixture.open()

        return SharedShelves(CommunityPickRepository(database.handler), flush)
    }

    @Test
    fun thePickerListsTheShelvesOfThePhoneByTheirServerIdAndSharingKeepsTheShowcase() = runTest {
        val calls = mutableListOf<SocialPreferencesRequest?>()
        val fixture = DatabaseFixture.open()
        val novel = fixture.readNovel("Rivière", 2).novel
        fixture.shelf("À lire", listOf(novel.id), serverId = SHELF)

        val model = PrivacyViewModel(members { patch ->
            calls.add(patch)
            initial.copy(shareLibrary = patch?.shareLibrary == true,
                sharedShelfIds = patch?.sharedShelfIds.orEmpty())
        }, users, shelves(fixture))

        model.onAction(PrivacyAction.Load(shelves = true))
        assertEquals(listOf(SHELF to 1L), model.uiState.value.shelves?.map { it.id to it.count })
        assertEquals(initial, model.uiState.value.preferences)

        val choose = SocialPreferencesRequest(shareLibrary = true, sharedShelfIds = listOf(SHELF))
        model.onAction(PrivacyAction.Change(choose))
        assertEquals(listOf(null, choose), calls)
        assertEquals(initial.showcaseNovelIds, model.uiState.value.preferences?.showcaseNovelIds)
    }

    @Test
    fun quickChangesStayVisibleWhileEarlierAnswersArriveAndOnlyTheRefusedChoiceRollsBack() = runTest {
        val first = CompletableDeferred<SocialPreferencesResponse>()
        val second = CompletableDeferred<SocialPreferencesResponse>()
        val patches = mutableListOf<SocialPreferencesRequest>()
        val model = PrivacyViewModel(members { patch ->
            if (patch == null) return@members initial

            patches.add(patch)

            if (patches.size == 1) first.await() else second.await()
        }, users, shelves())

        model.onAction(PrivacyAction.Load())
        model.onAction(PrivacyAction.Change(SocialPreferencesRequest(showStats = true)))
        assertEquals(true, model.uiState.value.preferences?.showStats)

        model.onAction(PrivacyAction.Change(SocialPreferencesRequest(showStats = false)))
        assertEquals(false, model.uiState.value.preferences?.showStats)
        assertEquals(1, patches.size)

        first.complete(initial.copy(showStats = true))
        assertEquals(false, model.uiState.value.preferences?.showStats)
        assertEquals(listOf(true, false), patches.map { it.showStats })

        second.completeExceptionally(IOException("offline"))
        assertEquals(true, model.uiState.value.preferences?.showStats)
        assertEquals(ApiResult.Error(null, "offline"), model.uiState.value.error)
    }

    @Test
    fun anOfflineSavePreservesTheLastServerAudienceAndThePreviewTarget() = runTest {
        val offline = ApiResult.Error(null, "offline")
        val model = PrivacyViewModel(members {
            if (it == null) initial else throw IOException("offline")
        }, users, shelves())

        model.onAction(PrivacyAction.Load(preview = true))
        model.onAction(PrivacyAction.Change(SocialPreferencesRequest(privateProfile = true)))
        assertEquals(initial, model.uiState.value.preferences)
        assertEquals(31L, model.uiState.value.memberId)
        assertEquals(offline, model.uiState.value.error)

        model.onAction(PrivacyAction.Load())
        assertNull(model.uiState.value.error)
    }

    @Test
    fun aServerOutOfReachStillShowsThePageOfTheMembersBlockedAndMuted() = runTest {
        val retried = CompletableDeferred<SocialPreferencesResponse>()
        var calls = 0
        val model = PrivacyViewModel(members { if (++calls == 1) throw IOException("offline") else retried.await() },
            users, shelves())
        val loading = model.uiState.value.isShown

        model.onAction(PrivacyAction.Load())

        val failed = model.uiState.value

        model.onAction(PrivacyAction.Load())

        val retrying = model.uiState.value

        assertFalse(loading)
        assertTrue(failed.isShown && failed.error != null)
        assertTrue(retrying.isShown && retrying.busy)
    }

    @Test
    fun aShelfTheServerDoesNotKnowYetFlushesTheSyncFirstAndStaysOutUntilItHasAnId() = runTest {
        val fixture = DatabaseFixture.open()
        var flushes = 0
        fixture.shelf("Nouvelle", emptyList())

        val model = PrivacyViewModel(members { initial }, users, shelves(fixture) { flushes++ })

        model.onAction(PrivacyAction.Load(shelves = true))

        assertEquals(1, flushes)
        assertEquals(emptyList<Any>(), model.uiState.value.shelves)
    }
}
