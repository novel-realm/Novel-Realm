package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.feature.socialfeed.paging.refreshed
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedUiStateRevealTest {
    @Test
    fun aVeiledMarkerNeverRecoversThePreviouslyRevealedWords() {
        val original = socialPost(7, text = "Secret").copy(replyCount = 1)
        val marker = original.withoutPublication().copy(spoilerHidden = true)
        val state = FeedUiState(listOf(marker), revealed = mapOf(7L to original))

        assertEquals(listOf(marker), state.visible)
    }

    @Test
    fun theMarkedDiscussionCanBeRevealedWhileWithdrawalCanStillBeUndone() {
        val post = socialPost(7, text = "Ending").copy(mine = true, spoiler = true, replyCount = 1)
        val pending = PendingCommit(post.id, NrNotice("undo", UiText.Raw("Removed")))
        val state = FeedUiState(posts = listOf(post), deleting = listOf(pending))
        val marker = state.visible.single()

        assertEquals(post.withoutPublication(), state.revealing(marker, marker).revealed[post.id])
        assertEquals(state, state.revealing(post, post))
    }

    @Test
    fun aLateRevealCannotRestoreThePostOrTheReviewThatWasRemoved() {
        val original = socialPost(7, kind = SocialPostKind.REVIEW, text = "Caption")
        val review = original.copy(content = original.content?.copy(reviewId = 24, reviewText = "Ending"))
        val veiled = review.copy(content = null, spoilerHidden = true)
        val marker = review.withoutPublication().copy(replyCount = 1)
        val withdrawn = FeedUiState(posts = listOf(veiled)).applied(PostChange.Withdrawn(7, marker))
        val detached = FeedUiState(posts = listOf(review)).applied(PostChange.Detached(SocialPostKind.REVIEW, 24))

        assertEquals(withdrawn, withdrawn.revealing(veiled, review))
        assertEquals(detached, detached.revealing(veiled, review))
        assertEquals(listOf(review), FeedUiState(posts = listOf(veiled)).revealing(veiled, review).visible)
    }

    @Test
    fun revealingOnePostLeavesItsNeighboursVeiledEvenAcrossAPageRefresh() {
        val posts = listOf(3L, 2L, 1L).map { socialPost(it).copy(spoilerHidden = true, content = null) }
        val open = socialPost(2)
        val state = FeedUiState(posts, loaded = true).revealing(posts[1], open)

        val updated = state.refreshed(posts, null)

        assertEquals(listOf(posts.first(), open, posts.last()), updated.visible)
        assertEquals(setOf(2L), updated.revealed.keys)
    }

    @Test
    fun aPostEditedSinceTheFeedLoadedOpensOnItsNewWords() {
        val gate = socialPost(6).copy(spoilerHidden = true, content = null)
        val edited = socialPost(6, text = "The new ending").copy(edited = true, updatedAt = "2026-12-26T13:04:00Z")

        val opened = FeedUiState(listOf(gate), loaded = true).revealing(gate, edited)
        val refreshed = opened.refreshed(listOf(edited.copy(spoilerHidden = true, content = null)), null)

        assertEquals(listOf(edited), opened.visible)
        assertEquals(listOf(edited), refreshed.visible)
    }

    @Test
    fun aNewVersionOfAMarkedPostNeedsItsOwnReveal() {
        val original = socialPost(6, text = "An introduction").copy(spoiler = true)
        val edited = original.copy(edited = true, updatedAt = "2026-12-26T13:04:00Z",
            content = original.content?.copy(text = "The ending"))
        val opened = FeedUiState(listOf(original), loaded = true).revealing(original, original)

        val refreshed = opened.refreshed(listOf(edited), null)

        assertEquals(listOf(edited), refreshed.visible)
        assertEquals(emptyMap<Long, SocialPostResponse>(), refreshed.revealed)
        assertEquals(refreshed, refreshed.revealing(original, original))
    }

    @Test
    fun aDelayedRevealCannotRestoreADeletedAuthorsName() {
        val open = socialPost(6, text = "Dracula")
        val gate = open.copy(spoilerHidden = true, content = null)
        val anonymous = gate.copy(author = gate.author.copy(deleted = true, pseudo = ""))
        val state = FeedUiState(listOf(anonymous), loaded = true)

        val late = state.revealing(gate, open)

        assertEquals(listOf(anonymous), late.visible)
        assertEquals(emptyMap<Long, SocialPostResponse>(), late.revealed)
    }

    @Test
    fun aNewSpoilerMarkClosesAnEarlierRevealEvenIfItsAnswerIsLate() {
        val open = socialPost(9, text = "The castle")
        val gate = open.copy(spoilerHidden = true, content = null)
        val state = FeedUiState(listOf(gate), loaded = true)
        val marked = gate.copy(spoiler = true)

        val again = state.revealing(gate, open).refreshed(listOf(marked), null)
        val late = state.refreshed(listOf(marked), null).revealing(gate, open)

        assertEquals(listOf(marked), again.visible)
        assertEquals(emptyMap<Long, SocialPostResponse>(), again.revealed)
        assertEquals(again, late)
    }

    @Test
    fun aRevealedPostShowsItsContentInPlaceOfTheLine() {
        val veiled = socialPost(5).copy(spoilerHidden = true)
        val content = requireNotNull(socialPost(5, text = "Il revient au chapitre 12.").content)
        val state = FeedUiState(listOf(veiled), loaded = true)

        val open = veiled.copy(content = content, book = veiled.book, spoilerHidden = false)
        val revealed = state.copy(revealed = mapOf(5L to open)).visible.single()

        assertEquals(veiled, state.visible.single())
        assertEquals(false to content, revealed.spoilerHidden to revealed.content)
    }
}
