package com.novelrealm.mobile.feature.profile.quotes.panel

import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.data.card.shown.CardAuthor
import com.novelrealm.mobile.core.data.card.shown.CardOrigin
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.profile.paging.ProfilePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val PINNED_POST = 40L

private fun removal(tile: QuoteTile) =
    PendingCommit(tile, NrNotice("removal/${tile.key}", UiText.Resource(R.string.profile_quote_removed_message),
        UiText.Resource(R.string.common_undo)))

class ProfileQuotesUiStateTest {
    @Test
    fun thePinnedPublicationIsNotRepeatedInTheGrid() {
        val pinned = published(PINNED_POST)
        val state = ProfileQuotesUiState(page = page(published(PINNED_POST), published(41)), pinned = pinned)

        assertEquals(listOf(41L), state.tiles.map { it.id })
    }

    @Test
    fun thePinnedCardComesFirstAndOnceInTheOrderOfTheGrid() {
        val pinned = published(PINNED_POST)
        val state = ProfileQuotesUiState(page = page(published(41), published(PINNED_POST), published(42)),
            pinned = pinned)

        assertEquals(listOf(PINNED_POST, 41L, 42L), state.ordered.map { it.id })
    }

    @Test
    fun revealingThePinnedCardShowsItsWordsAndLeavesAnotherPinAlone() {
        val veiled = published(PINNED_POST).copy(spoilerHidden = true)
        val state = ProfileQuotesUiState(pinned = veiled)
        val shown = published(PINNED_POST)

        assertEquals(NrVeilReason.Beyond, state.veil(checkNotNull(state.pinned)))

        val opened = state.revealed(veiled, shown)
        assertEquals(shown, opened.pinned)
        assertNull(opened.veil(shown))
        assertEquals(veiled, state.revealed(published(41), published(41)).pinned)
    }

    @Test
    fun aPinnedCardEditedSinceItLoadedOpensOnItsNewWordsUnlessItChangedDuringTheReveal() {
        val veiled = published(PINNED_POST).copy(spoilerHidden = true)
        val shown = published(PINNED_POST).copy(postUpdatedAt = "2026-12-27T12:00:00Z", spoiler = true)
        val newer = veiled.copy(postUpdatedAt = "2026-12-27T13:00:00Z", spoiler = true)

        val opened = ProfileQuotesUiState(pinned = veiled).revealed(veiled, shown)
        assertEquals(shown, opened.pinned)
        assertNull(opened.veil(shown))

        val changed = ProfileQuotesUiState(pinned = newer).revealed(veiled, shown)
        assertEquals(newer, changed.pinned)
        assertEquals(NrVeilReason.Beyond, changed.veil(newer))
    }

    @Test
    fun withoutAPinnedCardTheGridKeepsItsOwnOrder() {
        val state = ProfileQuotesUiState(page = page(published(41), published(42)))

        assertEquals(listOf(41L, 42L), state.ordered.map { it.id })
    }

    @Test
    fun aSavedQuoteAndAPublicationWithTheSameNumberHaveTheirOwnKeys() {
        val saved = saved(5, postId = null)
        val publication = published(5)

        assertNotEquals(saved.key, publication.key)
        assertNotEquals(cardKey(publication, pinned = true), cardKey(publication, pinned = false))
    }

    @Test
    fun moderationIsShownOnlyOnTheOwnersHiddenPublication() {
        val hidden = socialPost(5, kind = SocialPostKind.QUOTE).copy(mine = true, takenDown = true)
        val saved = quote(1, 2, 3).copy(publishedPostId = hidden.id)

        assertEquals(true, QuoteTile.of(hidden).takenDown)
        assertEquals(false, QuoteTile.of(hidden.copy(mine = false)).takenDown)
        assertEquals(false, QuoteTile.of(hidden.copy(takenDown = false)).takenDown)
        assertEquals(false, QuoteTile.of(hidden.copy(deleted = true)).takenDown)
        assertEquals(false, QuoteTile.of(saved).takenDown)
    }

    @Test
    fun theSelectionKeepsTheQuotesBeingDeletedOutOfTheGrid() {
        val first = saved(1, postId = 9)
        val second = saved(2, postId = null)
        val state = ProfileQuotesUiState(owner = true, segment = QuoteSegment.All, page = page(first, second),
            selection = setOf(second.key), removals = listOf(removal(first)))

        assertEquals(listOf(second), state.tiles)
        assertEquals(listOf(second), state.selected)
        assertEquals(true, state.selecting)
    }

    @Test
    fun thePinnedCardCanBeSelectedInEitherSegment() {
        val pinned = published(PINNED_POST)
        val state = ProfileQuotesUiState(owner = true, segment = QuoteSegment.Published,
            page = page(published(41)), pinned = pinned, selection = setOf(pinned.key))

        assertEquals(listOf(pinned), state.selected)
    }

    @Test
    fun aVisitorSeesAQuoteMarkedAsASpoilerVeiledUntilTheyRevealIt() {
        val marked = published(41).copy(spoiler = true)
        val visitor = ProfileQuotesUiState(page = page(marked))

        assertEquals(NrVeilReason.Marked, visitor.veil(marked))
        assertNull(visitor.copy(unveiled = setOf(marked.revealKey)).veil(marked))
        assertNull(visitor.copy(owner = true).veil(marked))
        assertEquals(NrVeilReason.Beyond, visitor.veil(published(42).copy(spoilerHidden = true)))
    }

    @Test
    fun deletingThePinnedCardTakesItOutOfTheGrid() {
        val pinned = published(PINNED_POST)
        val state = ProfileQuotesUiState(page = page(published(41)), pinned = pinned,
            removals = listOf(removal(pinned)))

        assertEquals(listOf(41L), state.ordered.map { it.id })
    }

    @Test
    fun pinningMovesTheCardFirstAndOnce() {
        val tile = saved(1, postId = 9)
        val state = ProfileQuotesUiState(page = page(saved(2, postId = null), tile)).copy(pinned = tile)

        assertEquals(listOf(1L, 2L), state.ordered.map { it.id })
    }

    @Test
    fun unpinningPutsTheCardBackInItsPlace() {
        val tile = saved(1, postId = 9)
        val state = ProfileQuotesUiState(page = page(saved(2, postId = null), tile), pinned = tile).copy(pinned = null)

        assertEquals(listOf(2L, 1L), state.ordered.map { it.id })
    }

    @Test
    fun aCardJustMadeOnThisPhoneShowsBeforeTheServerHasIt() {
        val made = CardPrint(local = "sea.jpg", createdAt = "2026-12-06T12:00:00Z")
        val tile = saved(1, postId = null)

        assertEquals(made, tile.live(mapOf(1L to made)).print)
        assertEquals(tile, tile.live(mapOf(2L to made)))
    }

    @Test
    fun theOwnerOpensTheirQuoteAndAVisitorThePublication() {
        val author = CardAuthor(7, "Margaux", null)

        assertEquals(CardOrigin.Quote(1), saved(1, postId = 9).shown()?.origin)
        assertEquals(CardOrigin.Post(41), published(41).copy(author = author).shown()?.origin)
        assertNull(published(41).copy(postId = null, author = author).shown())
    }

    @Test
    fun onlyAFirstPageWithNothingToKeepShowsTheSkeletonTiles() {
        val first = ProfileQuotesUiState(page = ProfilePage())
        val pull = ProfileQuotesUiState(page = ProfilePage(listOf(published(41)), refreshing = true))
        val append = ProfileQuotesUiState(page = ProfilePage(listOf(published(41)), cursor = "1"))

        assertEquals(listOf(true, false, false), listOf(first, pull, append).map { it.firstPageLoading })
    }

    private fun page(vararg tiles: QuoteTile) = ProfilePage(tiles.toList(), loading = false)

    private fun saved(id: Long, postId: Long?) = QuoteTile(id, passage, id, postId, saved = true)

    private fun published(id: Long) = QuoteTile(id, passage, id + 100, id, saved = false)

    private val passage = CardPassage("Une phrase", 1, "Roman", null, 3, "Le départ")
}
