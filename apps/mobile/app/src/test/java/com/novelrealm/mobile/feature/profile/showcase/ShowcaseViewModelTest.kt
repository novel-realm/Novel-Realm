package com.novelrealm.mobile.feature.profile.showcase

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.ShowcaseNovelResponse
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.mobile.core.data.account.MEMBER_ID
import com.novelrealm.mobile.core.data.account.MemberApiFixture
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ShowcaseViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    /** The novels the link lane was asked for, which it links to the server's work [linkedTo] when it is set. */
    private val asked = mutableListOf<Long>()
    private var linkedTo: Long? = null

    private suspend fun page(api: MemberApiFixture, handle: SavedStateHandle = SavedStateHandle(),
        fixture: DatabaseFixture? = null): ShowcaseViewModel {
        val database = fixture ?: DatabaseFixture.open()
        val picks = CommunityPickRepository(database.handler)
        val links = AwaitNovelLink(picks, { novelId ->
            asked += novelId
            linkedTo?.let { database.linkNovel(novelId, it) }
        }, {}, budget = 1.seconds)

        return ShowcaseViewModel(MEMBER_ID, handle, api.members, picks, links)
    }

    @Test
    fun restoredSelectionKeepsPublishedBooksAndSavesOnlyTheShowcaseAfterRetry() = runTest {
        val api = MemberApiFixture()
        val published = (1L..3L).map { ShowcaseNovelResponse("M. Han", null, it, null, "Roman $it") }
        api.showcase = published

        val handle = SavedStateHandle(mapOf("chosen" to longArrayOf(3, 1, 77)))
        val page = page(api, handle)
        assertEquals(listOf(3L, 1L), page.uiState.value.selected)
        assertEquals(published, page.uiState.value.books)

        page.onAction(ShowcaseAction.Toggle(2))
        page.onAction(ShowcaseAction.Toggle(4))

        val expected = SocialPreferencesRequest(showcaseNovelIds = listOf(3L, 1L, 2L))
        api.preferenceFailure = IOException("offline")
        page.onAction(ShowcaseAction.Save)
        assertFalse(page.uiState.value.saved)
        assertEquals(expected.showcaseNovelIds, page.uiState.value.selected)

        api.preferenceFailure = null
        page.onAction(ShowcaseAction.Save)
        assertTrue(page.uiState.value.saved)
        assertEquals(listOf(expected, expected), api.preferenceWrites)
    }

    @Test
    fun aNovelReplacesAChosenOneAtItsRankAndNothingElseMoves() {
        assertEquals(listOf(9L, 5L, 3L), listOf(9L, 2L, 3L).replacing(outgoing = 2, incoming = 5))
        assertEquals(listOf(9L, 2L, 3L), listOf(9L, 2L, 3L).replacing(outgoing = 4, incoming = 5))
        assertEquals(listOf(9L, 2L, 3L), listOf(9L, 2L, 3L).replacing(outgoing = 2, incoming = 3))
    }

    @Test
    fun theShelfIsFullAtThreeAndListsTheChosenInTheirOrder() {
        val books = (1L..4L).map { ShowcaseNovelResponse("Mira", null, it, null, "Roman $it") }
        val state = ShowcaseUiState(books, selected = listOf(3L, 1L, 4L))

        assertTrue(state.full)
        assertEquals(listOf(3L, 1L, 4L), state.chosen.map { it.id })
        assertFalse(state.copy(selected = listOf(3L)).full)
    }

    @Test
    fun theLibraryOfThePhoneFollowsTheBooksShownAndANovelTheServerKnowsComesByItsId() = runTest {
        val api = MemberApiFixture()
        val fixture = DatabaseFixture.open()
        val known = fixture.readNovel("Connu", 2)
        val unknown = fixture.readNovel("Inconnu", 2)
        fixture.readNovel("Lu seulement", 2, read = 1, favorite = false)
        api.showcase = listOf(ShowcaseNovelResponse("M. Han", null, 1, null, "Roman 1"))

        fixture.linkNovel(known.novel.id, 20)

        val page = page(api, fixture = fixture)

        assertEquals(listOf(1L, -unknown.novel.id, 20L), page.uiState.value.books?.map { it.id })
        assertEquals(listOf(1L), page.uiState.value.selected)
    }

    @Test
    fun aNovelTheServerDoesNotKnowIsLinkedWhenPickedAndJoinsTheShowcaseByItsServerId() = runTest {
        val api = MemberApiFixture()
        val fixture = DatabaseFixture.open()
        val novel = fixture.readNovel("Inconnu", 2).novel
        linkedTo = 50

        val page = page(api, fixture = fixture)
        page.onAction(ShowcaseAction.Toggle(-novel.id))

        assertEquals(listOf(novel.id), asked)
        assertEquals(listOf(50L), page.uiState.value.selected)
        assertEquals(listOf(50L), page.uiState.value.books?.map { it.id })
        assertNull(page.uiState.value.unlinked)
    }

    @Test
    fun aNovelTheServerCannotLinkStaysOutOfTheShowcaseAndSaysSo() = runTest {
        val api = MemberApiFixture()
        val fixture = DatabaseFixture.open()
        val novel = fixture.readNovel("Inconnu", 2).novel

        val page = page(api, fixture = fixture)
        page.onAction(ShowcaseAction.Toggle(-novel.id))
        main.dispatcher.scheduler.advanceUntilIdle()

        assertEquals(emptyList<Long>(), page.uiState.value.selected)
        assertEquals(listOf(-novel.id), page.uiState.value.books?.map { it.id })
        assertEquals(LinkStanding.DELAYED, page.uiState.value.unlinked)
    }
}
