package com.novelrealm.mobile.core.ui.comment.discussion

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscussionUiStateTest {

    private val gif = gif(id = "g", url = "https://gif/anim.gif").copy(previewUrl = "https://gif/still.png")
    private val edit = ComposerTarget.Edit(chapterComment(id = 1, body = "Avant").toThreadComment(), rootId = null)

    @Test
    fun aReplyAlreadySeenByLiveUpdatesIsNotCountedTwiceOnRetry() {
        val reply = chapterComment(id = 2, body = "Here").toThreadComment()
        val root = chapterComment(id = 1, body = "Hello").toThreadComment().copy(replies = listOf(reply))
        val state = DiscussionUiState(threads = listOf(root), total = 2, draft = "Here", isSending = true)

        val sent = state.withPublished(reply, root.id)

        assertEquals(state.threads, sent.threads)
        assertEquals(2L, sent.total)
        assertFalse(sent.isSending)
        assertEquals("", sent.draft)
    }

    @Test
    fun aBlankDraftCannotBeSentUnlessAGifCarriesTheNewMessage() {
        assertFalse(DiscussionUiState(draft = "   ").canSend)
        assertTrue(DiscussionUiState(draft = "Bravo").canSend)
        assertTrue(DiscussionUiState(draft = "", attachedGif = gif).canSend)
        assertFalse(DiscussionUiState(draft = "", attachedGif = gif, target = edit).canSend)
    }

    @Test
    fun anOpenDraftCanOnlyAnswerALiveMessageUnderADeletedRoot() {
        val reply = chapterComment(id = 2, body = "Still here").toThreadComment()
        val root = chapterComment(id = 1, body = "Before").toThreadComment().copy(replies = listOf(reply))
        val state = DiscussionUiState(threads = listOf(root), total = 2, draft = "Hello",
            target = ComposerTarget.Reply(root.id, "Ada"))

        val deleted = state.withDeleted(root.id)

        assertTrue(state.canSend)
        assertFalse(deleted.canSend)
        assertEquals("Hello", deleted.draft)
        assertTrue(deleted.copy(target = ComposerTarget.Reply(root.id, "Bob", reply.id)).canSend)
    }

    @Test
    fun nothingCanBeSentWhileAMessageIsSending() {
        assertFalse(DiscussionUiState(draft = "Bravo", isSending = true).canSend)
    }

    @Test
    fun aGifJoinsOnlyANewMessageWhenTheServerOffersThem() {
        assertTrue(DiscussionUiState(gifAvailable = true).canAttachGif)
        assertFalse(DiscussionUiState(gifAvailable = false).canAttachGif)
        assertFalse(DiscussionUiState(gifAvailable = true, attachedGif = gif).canAttachGif)
        assertFalse(DiscussionUiState(gifAvailable = true, target = edit).canAttachGif)
    }

    @Test
    fun openingTheComposerClearsThePreviousAttempt() {
        val previous = DiscussionUiState(
            sendError = UiText.Resource(R.string.error_api_service_unavailable),
            mentions = MentionSuggestionsUiState("A", listOf(mentionSuggestion(1, "Alice"))),
            attachedGif = gif,
        )

        val opened = previous.withComposerOpen(ComposerTarget.Reply(rootId = 2, toPseudo = "Bob"), draft = "@Bob ")

        assertEquals(
            DiscussionUiState(composerOpen = true, target = ComposerTarget.Reply(2, "Bob"), draft = "@Bob "),
            opened,
        )
    }

    @Test
    fun aRefusalReadInItsNoticeIsNotShownAgainAndTheRestStays() {
        val refused = DiscussionUiState(actionError = UiText.Resource(R.string.error_api_service_unavailable),
            highlightedCommentId = 3)

        assertEquals(DiscussionUiState(highlightedCommentId = 3),
            refused.seen(DiscussionAction.ActionErrorShown))
        assertEquals(DiscussionUiState(), refused.copy(actionError = null)
            .seen(DiscussionAction.HighlightShown))
    }

    @Test
    fun closingAnEditForgetsItsDraft() {
        val open = DiscussionUiState(composerOpen = true, draft = "Brouillon", target = edit, gifPickerOpen = true)

        assertEquals(DiscussionUiState(), open.withComposerClosed())
    }

    @Test
    fun closingANewMessageKeepsItsDraftAndItsGifForTheNextOpening() {
        val open = DiscussionUiState(
            composerOpen = true,
            draft = "Brouillon",
            attachedGif = gif,
            gifPickerOpen = true,
            sendError = UiText.Resource(R.string.error_api_service_unavailable),
        )

        val closed = open.withComposerClosed()

        assertEquals(DiscussionUiState(draft = "Brouillon", attachedGif = gif), closed)
        assertTrue(closed.resumesDraft(DiscussionAction.StartNewThread))
    }

    @Test
    fun aKeptReplyResumesOnlyForTheSameMessage() {
        val target = ComposerTarget.Reply(rootId = 2, toPseudo = "Bob")
        val kept = DiscussionUiState(draft = "@Bob merci", target = target)
        val sameReply = DiscussionAction.StartReply(rootId = 2, toUserId = 20, toPseudo = "Bob", mention = true)
        val otherReply = DiscussionAction.StartReply(rootId = 3, toUserId = 20, toPseudo = "Bob", mention = true)

        assertTrue(kept.resumesDraft(sameReply))
        assertFalse(kept.resumesDraft(otherReply))
        assertFalse(kept.resumesDraft(DiscussionAction.StartNewThread))
        assertEquals("@Bob ", kept.afterComposer(otherReply).draft)
        assertEquals("@Bob merci", kept.afterComposer(sameReply).draft)
    }

    @Test
    fun anEmptyKeptDraftDoesNotResume() {
        assertFalse(DiscussionUiState(draft = "  ").resumesDraft(DiscussionAction.StartNewThread))
    }

    @Test
    fun aPublishedReplyClosesTheComposerAndCountsOneMoreMessage() {
        val root = chapterComment(id = 2, body = "Racine").toThreadComment()
        val created = chapterComment(id = 3, body = "Réponse").toThreadComment()
        val sending = DiscussionUiState(
            threads = listOf(root),
            total = 1,
            composerOpen = true,
            isSending = true,
            draft = "Réponse",
            target = ComposerTarget.Reply(rootId = 2, toPseudo = null),
        )

        val expected = DiscussionUiState(
            threads = listOf(root.copy(replies = listOf(created))),
            total = 2,
            highlightedCommentId = 3,
            replyCounts = mapOf(2L to 1),
        )

        assertEquals(expected, sending.withPublished(created, rootId = 2))
    }

    @Test
    fun pointingAtAReplyUnfoldsItsThreadDownToItAndPointingAtARootUnfoldsTheFirstPage() {
        val state = DiscussionUiState(threads = listOf(thread(1, replies = 8), thread(20, replies = 2)))

        assertEquals(mapOf(1L to 7), state.highlighting(8).replyCounts)
        assertEquals(mapOf(1L to 5), state.highlighting(1).replyCounts)
        assertEquals(mapOf(20L to 2), state.highlighting(20).replyCounts)
        assertEquals(mapOf(1L to 7), state.highlighting(8).highlighting(3).replyCounts)
        assertEquals(emptyMap<Long, Int>(), state.highlighting(99).replyCounts)
    }

    @Test
    fun aReplyUnfoldsItsThreadFromTheMomentItLeavesAndAFoldAfterwardsHolds() {
        val answer = DiscussionUiState(threads = listOf(thread(1, replies = 2)), draft = "Here",
            target = ComposerTarget.Reply(rootId = 1, toPseudo = null))

        assertEquals(answer, answer.unfoldingSent())

        val sending = answer.copy(isSending = true).unfoldingSent()
        assertEquals(mapOf(1L to 3), sending.replyCounts)

        val sent = sending.withPublished(chapterComment(id = 9).toThreadComment(), rootId = 1)
        val folded = sent.seen(DiscussionAction.ShowReplies(1, 0))
        assertEquals(mapOf(1L to 0), folded.seen(DiscussionAction.HighlightShown).replyCounts)
    }

    private fun thread(id: Long, replies: Int) = chapterComment(id).toThreadComment()
        .copy(replies = List(replies) { chapterComment(id + it + 1).toThreadComment() })

    @Test
    fun aSavedEditClosesTheComposerAndReplacesTheMessage() {
        val saved = chapterComment(id = 1, body = "Après").toThreadComment().copy(edited = true)
        val sending = DiscussionUiState(
            threads = listOf(edit.comment),
            composerOpen = true,
            isSending = true,
            draft = "Après",
            target = edit,
        )

        val expected = DiscussionUiState(threads = listOf(saved), highlightedCommentId = 1)

        assertEquals(expected, sending.withEdited(saved, rootId = null))
    }

    @Test
    fun aDeletionNeverTakesTheTotalBelowZero() {
        val state = DiscussionUiState(threads = listOf(chapterComment(id = 1).toThreadComment()), total = 0)

        assertEquals(DiscussionUiState(threads = emptyList(), total = 0), state.withDeleted(1))
    }

    @Test
    fun theTitleOfTheCommentsShowsTheirCountOnceThereIsOne() {
        assertEquals(UiText.Resource(R.string.reader_passage_title), commentsTitle(0))
        assertEquals(UiText.Plural(R.plurals.reader_comment_count_title, 4), commentsTitle(4))
    }
}
