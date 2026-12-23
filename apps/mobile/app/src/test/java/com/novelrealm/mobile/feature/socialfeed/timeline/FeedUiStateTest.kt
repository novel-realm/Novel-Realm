package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.client.model.PostShape
import com.novelrealm.client.model.PostVeilResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.after
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedUiStateTest {
    @Test
    fun anOlderPostWithoutDeletionFlagsStillHasItsWordsAndActions() {
        val original = socialPost(5, text = "Chapter twelve")
        val previous = Json.encodeToString(SocialPostResponse.serializer(), original)

        assertEquals(original, Json.decodeFromString<SocialPostResponse>(previous))
        assertEquals(false, original.deleted)
        assertEquals(false, original.attachmentDeleted)
    }

    @Test
    fun deletingAReviewKeepsThePostsOwnWordsAndReactionsAndClearsItsRevealedContent() {
        val post = socialPost(7, kind = SocialPostKind.REVIEW, text = "My introduction")
        val reviewed = post.copy(content = post.content?.copy(reviewText = "Ending", rating = 5, reviewId = 24),
            reactionCount = 3, replyCount = 2)
        val state = FeedUiState(posts = listOf(reviewed), revealed = mapOf(reviewed.id to reviewed))

        val updated = state.applied(PostChange.Detached(SocialPostKind.REVIEW, 24))

        assertEquals(listOf(post.copy(attachmentDeleted = true, reactionCount = 3, replyCount = 2)), updated.visible)
        assertEquals(emptyMap<Long, SocialPostResponse>(), updated.revealed)
    }

    @Test
    fun aDeletedQuoteWithoutACaptionLeavesOnlyItsDiscussionAndNoFormerReaderDetails() {
        val original = socialPost(7, kind = SocialPostKind.QUOTE, text = "")
        val quote = original.copy(content = original.content?.copy(quotedText = "Opening", quoteId = 24),
            reacted = true, reactionCount = 3, replyCount = 2)
        val state = FeedUiState(posts = listOf(quote))
        val change = PostChange.Detached(SocialPostKind.QUOTE, 24)

        val marker = state.applied(change).visible.single()

        assertEquals(true, marker.deleted)
        assertEquals(true, marker.attachmentDeleted)
        assertEquals(SocialPostKind.QUOTE, marker.kind)
        assertEquals(2L, marker.replyCount)
        assertEquals(0L, marker.reactionCount)
        assertEquals(null, marker.content)
        assertEquals("", marker.author.pseudo)
        assertEquals(emptyList<SocialPostResponse>(),
            FeedUiState(posts = listOf(quote.copy(replyCount = 0))).applied(change).visible)
    }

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
    fun aReportedReviewTakesAwayThePostsThatShareItWithTheirWordsAndReplies() {
        val note = socialPost(6, text = "Another book")
        val original = socialPost(7, kind = SocialPostKind.REVIEW, text = "Caption")
        val review = original.copy(content = original.content?.copy(reviewId = 24, reviewText = "Ending"),
            replyCount = 2)
        val state = FeedUiState(posts = listOf(review, note), revealed = mapOf(review.id to review))

        val updated = state.applied(PostChange.ReviewReported(24))

        assertEquals(listOf(note), updated.visible)
        assertEquals(emptyMap<Long, SocialPostResponse>(), updated.revealed)
    }

    @Test
    fun aReportedReviewTakesAwayThePostThatVeilsItAndALateRevealOrPageCannotBringItBack() {
        val original = socialPost(7, kind = SocialPostKind.REVIEW, text = "Caption")
        val review = original.copy(content = original.content?.copy(reviewId = 24, reviewText = "Ending"))
        val veiled = review.copy(content = null, spoilerHidden = true,
            veil = PostVeilResponse(colour = null, ratio = null, reviewId = 24, shape = PostShape.TEXT))
        val reported = PostChange.ReviewReported(24)

        val updated = FeedUiState(posts = listOf(veiled), pending = listOf(veiled)).applied(reported)

        assertEquals(FeedUiState(), updated)
        assertEquals(updated, updated.revealing(veiled, review))
        assertEquals(emptyList<SocialPostResponse>(), listOf(veiled).after(reported))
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
    fun refreshHoldsNewerPostsAndReplacesTheVisibleWindowByServerTime() {
        val older = post(40, 1)
        val removed = post(30, 2)
        val first = post(20, 3)
        val arrival = post(9, 4)
        val updated = first.copy(reacted = true)
        val previous = FeedUiState(listOf(first, removed, older), cursor = "older", loaded = true)

        val page = previous.refreshed(listOf(arrival, updated, older), null)

        assertEquals(listOf(arrival), page.pending)
        assertEquals(listOf(updated, older), page.posts)
        assertEquals(null, page.cursor)
    }

    @Test
    fun aPostHiddenFromItsPageComesBackInItsPlaceWhenTheUndoFollowsAReadingWithoutIt() {
        val posts = listOf(post(3, 3), post(2, 2), post(1, 1))
        val hidden = FeedUiState(posts = posts, loaded = true).applied(PostChange.Visibility(posts[1], hidden = true))

        val readAgain = hidden.refreshed(listOf(posts[0], posts[2]), null)

        assertEquals(listOf(posts[0], posts[2]), readAgain.visible)
        assertEquals(posts, readAgain.applied(PostChange.Visibility(posts[1], hidden = false)).visible)
    }

    @Test
    fun aPollAtTheSameTimestampKeepsTheOlderPageAndItsCursor() {
        val first = post(8, 3)
        val older = post(2, 1)
        val arrival = post(9, 3)
        val page = FeedUiState(listOf(first, older), cursor = "tail", loaded = true)
            .refreshed(listOf(arrival, first), "head")

        assertEquals(listOf(arrival), page.pending)
        assertEquals(listOf(first, older), page.posts)
        assertEquals("tail", page.cursor)
    }

    @Test
    fun runsOfTwoHiddenPostsOrMoreFoldIntoOneRowUntilOpened() {
        val shown = post(9, 5)
        val lone = post(8, 4).copy(spoilerHidden = true)
        val run = listOf(post(6, 2), post(5, 1), post(4, 0)).map { it.copy(spoilerHidden = true) }
        val posts = listOf(shown, lone, post(7, 3)) + run

        val folded = feedRows(posts, emptySet())
        val opened = feedRows(posts, setOf(6L))

        assertEquals(listOf("post-9", "post-8", "post-7", "run-6"), folded.map { it.key })
        assertEquals(run, (folded.last() as FeedRow.Veiled).posts)
        assertEquals(posts.map { "post-${it.id}" }, opened.map { it.key })
    }

    @Test
    fun anOpenedRunStaysOpenOnceItsFirstPostIsRevealed() {
        val revealed = post(6, 2)
        val rest = listOf(post(5, 1), post(4, 0)).map { it.copy(spoilerHidden = true) }

        val rows = feedRows(listOf(revealed) + rest, setOf(6L, 5L, 4L))

        assertEquals(listOf("post-6", "post-5", "post-4"), rows.map { it.key })
    }

    @Test
    fun theFilOpensOnTheCommunityWhileNoOneFollowedHasPosted() {
        val mine = post(2, 1).copy(mine = true)
        val followed = post(3, 2)

        assertEquals(null, firstScope(FeedUiState()))
        assertEquals(FeedScope.Community, firstScope(FeedUiState(listOf(mine), loaded = true)))
        assertEquals(FeedScope.Following, firstScope(FeedUiState(listOf(followed, mine), loaded = true)))
    }

    @Test
    fun theMembersOwnNewPostIsShownAtOnceRatherThanWaitingAsAnArrival() {
        val first = post(5, 1)
        val mine = post(6, 2).copy(mine = true)

        val page = FeedUiState(listOf(first), loaded = true).refreshed(listOf(mine, first), null)

        assertEquals(emptyList<SocialPostResponse>(), page.pending)
        assertEquals(listOf(mine, first), page.posts)
    }

    @Test
    fun theHeartTurnsAtOnceAndGoesBackToWhatTheServerKept() {
        val liked = post(5, 1).copy(reactionCount = 2)
        val waiting = post(6, 2)
        val state = FeedUiState(listOf(liked), pending = listOf(waiting), loaded = true)

        val tapped = state.toggledHeart(5).toggledHeart(6)
        val refused = tapped.hearted(5, reacted = false, count = 2)

        assertEquals(listOf(true to 3L), tapped.posts.map { it.reacted to it.reactionCount })
        assertEquals(listOf(true to 1L), tapped.pending.map { it.reacted to it.reactionCount })
        assertEquals(listOf(false to 2L), refused.posts.map { it.reacted to it.reactionCount })
        assertEquals(listOf(false to 0L), state.toggledHeart(6).toggledHeart(6).pending
            .map { it.reacted to it.reactionCount })
    }

    @Test
    fun whatThePostsPageDidAppliesToTheTabAtOnce() {
        val kept = post(5, 1)
        val deleted = post(6, 2)
        val state = FeedUiState(listOf(deleted, kept), loaded = true)

        val changed = state.applied(PostChange.Replied(5, 1)).applied(PostChange.Reacted(5, true, 4))
            .applied(PostChange.Withdrawn(6))

        assertEquals(listOf(kept.copy(replyCount = 1, reacted = true, reactionCount = 4)), changed.visible)
    }

    @Test
    fun aRevealedPostShowsItsContentInPlaceOfTheLine() {
        val veiled = post(5, 1).copy(spoilerHidden = true)
        val content = requireNotNull(socialPost(5, text = "Il revient au chapitre 12.").content)
        val state = FeedUiState(listOf(veiled), loaded = true)

        val open = veiled.copy(content = content, book = veiled.book, spoilerHidden = false)
        val revealed = state.copy(revealed = mapOf(5L to open)).visible.single()

        assertEquals(veiled, state.visible.single())
        assertEquals(false to content, revealed.spoilerHidden to revealed.content)
    }

    private fun post(id: Long, second: Int) = socialPost(id, "2026-12-05T12:00:0${second}Z")
}
