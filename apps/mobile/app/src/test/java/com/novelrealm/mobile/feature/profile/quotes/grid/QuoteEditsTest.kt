package com.novelrealm.mobile.feature.profile.quotes.grid

import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.FakeQuoteApi
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.profile.ProfileContentRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.profile.paging.ProfilePager
import com.novelrealm.mobile.feature.profile.paging.ProfileSlice
import com.novelrealm.mobile.feature.profile.quotes.panel.ProfileQuotesUiState
import com.novelrealm.mobile.feature.profile.quotes.panel.QuoteTile
import com.novelrealm.mobile.testing.unusedApi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuoteEditsTest {
    private val deleted = mutableListOf<Long>()
    private val api = FakeQuoteApi().apply { onDelete = { deleted += it } }
    private val quotes = QuoteRepository(api, unusedApi())
    private var reads = 0
    private val tile = QuoteTile(9, CardPassage("Le monde se tait.", 3, "Shadow Slave", null, 9, "Wishful Thinking"),
        quoteId = 9, postId = null, saved = true)
    private val scope = CoroutineScope(Job() + UnconfinedTestDispatcher())
    private val local = MutableStateFlow(ProfileQuotesUiState(owner = true))

    private val pager = ProfilePager(scope, QuoteTile::id) {
        reads++
        ApiResult.Success(ProfileSlice(listOf(tile), null))
    }

    private fun edits(feed: SocialFeedApi = unusedApi(), saved: ProfilePager<QuoteTile> = pager,
        posts: ProfilePager<QuoteTile> = pager): QuoteEdits {
        val publications = SocialPublicationRepository(unusedApi(), unusedApi(), unusedApi(), unusedApi(), unusedApi())
        val content = ProfileContentRepository(feed, publications, unusedApi(), unusedApi(), unusedApi())

        saved.load(true)

        return QuoteEdits(scope, content, quotes,
            QuoteGrid(local, { change -> local.update(change) }, saved, posts))
    }

    @Test
    fun aPinArrivingAfterTheQuoteWasHiddenOnlyReturnsOnUndo() {
        val waiting = CompletableDeferred<Unit>()
        val feed = object : SocialFeedApi by unusedApi() {
            override suspend fun post(id: Long, preview: Boolean?) =
                socialPost(id, kind = SocialPostKind.QUOTE).also { waiting.await() }
        }

        val edits = edits(feed)
        edits.pinned(tile.id)
        pager.visibility(tile.id, hide = true)
        edits.pinned(tile.id, refresh = true)
        waiting.complete(Unit)
        assertNull(local.value.pinned)

        pager.visibility(tile.id, hide = false)
        edits.pinned(tile.id, refresh = true)
        assertEquals(tile.id, local.value.pinned?.postId)
        scope.cancel()
    }

    @Test
    fun aDeletionStillUndoableIsSentWhenTheProfileLeaves() {
        val edits = edits()

        edits.remove(listOf(tile))
        assertEquals(listOf(tile), local.value.removals.map { it.key })
        assertEquals(emptyList<Long>(), deleted)

        scope.cancel()

        assertEquals(listOf(9L), deleted)
    }

    @Test
    fun undoingWithdrawalKeepsThePublicationAndItsPrivateQuote() {
        val edits = edits()
        val published = tile.copy(postId = 82)

        edits.withdraw(listOf(published))

        val pending = local.value.removals.single()
        edits.resolve(pending.notice.id, undo = true)
        scope.cancel()

        assertEquals(published, pending.key)
        assertEquals(emptyList<Long>(), deleted)
        assertEquals(emptyList<QuoteTile>(), local.value.removals.map { it.key })
    }

    @Test
    fun annulerKeepsTheQuoteAndSendsNothing() {
        val edits = edits()

        edits.remove(listOf(tile))
        edits.resolve(local.value.removals.single().notice.id, undo = true)
        scope.cancel()

        assertEquals(emptyList<Long>(), deleted)
        assertEquals(emptyList<QuoteTile>(), local.value.removals.map { it.key })
    }

    @Test
    fun deletingInTheReaderClearsThePinAndBothListsEvenIfTheRefreshFails() = runTest {
        val published = tile.copy(id = 82, postId = 82, saved = false)
        val posts = ProfilePager(scope, QuoteTile::id) { ApiResult.Success(ProfileSlice(listOf(published), null)) }
        val saved = ProfilePager(scope, QuoteTile::id) { ApiResult.Error(null, "offline") }
        val edits = edits(saved = saved, posts = posts)
        posts.load(true)
        saved.change { listOf(tile) }
        local.update { it.copy(pinned = published) }
        edits.follow {}

        quotes.delete(tile.id)

        assertNull(local.value.pinned)
        assertEquals(emptyList<QuoteTile>(), posts.page.value.items)
        assertEquals(emptyList<QuoteTile>(), saved.page.value.items)
        scope.cancel()
    }

    @Test
    fun aQuoteKeptFromAChapterReadsTheSavedQuotesAgainAndPrintsItsTilesAnew() = runTest {
        val reprinted = mutableListOf<Long>()
        val edits = edits()

        edits.follow { reprinted += it }
        api.onCreate = { chapterId, _ -> quote(10, 3, chapterId) }
        quotes.keep(9, CreateQuoteRequest(blockIndex = 0, endOffset = 4, startOffset = 0))

        assertEquals(2, reads)
        assertEquals(listOf(10L), reprinted)
        scope.cancel()
    }
}
