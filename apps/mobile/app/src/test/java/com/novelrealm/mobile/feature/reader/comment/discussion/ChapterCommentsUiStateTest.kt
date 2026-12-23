package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterCommentsUiStateTest {

    private val gif = gif(id = "g", url = "https://gif/anim.gif").copy(previewUrl = "https://gif/still.png")
    private val edit = ComposerTarget.Edit(chapterComment(id = 1, body = "Avant"), rootId = null)

    @Test
    fun aReplyAlreadySeenByLiveUpdatesIsNotCountedTwiceOnRetry() {
        val reply = chapterComment(id = 2, body = "Here")
        val root = chapterComment(id = 1, body = "Hello").copy(replies = listOf(reply))
        val state = ChapterCommentsUiState(threads = listOf(root), total = 2, draft = "Here", isSending = true)

        val sent = state.withPublished(reply, root.id)

        assertEquals(state.threads, sent.threads)
        assertEquals(2L, sent.total)
        assertFalse(sent.isSending)
        assertEquals("", sent.draft)
    }

    @Test
    fun aBlankDraftCannotBeSentUnlessAGifCarriesTheNewMessage() {
        assertFalse(ChapterCommentsUiState(draft = "   ").canSend)
        assertTrue(ChapterCommentsUiState(draft = "Bravo").canSend)
        assertTrue(ChapterCommentsUiState(draft = "", attachedGif = gif).canSend)
        assertFalse(ChapterCommentsUiState(draft = "", attachedGif = gif, target = edit).canSend)
    }

    @Test
    fun anOpenDraftCanOnlyAnswerALiveMessageUnderADeletedRoot() {
        val reply = chapterComment(id = 2, body = "Still here")
        val root = chapterComment(id = 1, body = "Before").copy(replies = listOf(reply))
        val state = ChapterCommentsUiState(threads = listOf(root), total = 2, draft = "Hello",
            target = ComposerTarget.Reply(root.id, "Ada"))

        val deleted = state.withDeleted(root.id, null)

        assertTrue(state.canSend)
        assertFalse(deleted.canSend)
        assertEquals("Hello", deleted.draft)
        assertTrue(deleted.copy(target = ComposerTarget.Reply(root.id, "Bob", reply.id)).canSend)
    }

    @Test
    fun nothingCanBeSentWhileAMessageIsSending() {
        assertFalse(ChapterCommentsUiState(draft = "Bravo", isSending = true).canSend)
    }

    @Test
    fun aGifJoinsOnlyANewMessageWhenTheServerOffersThem() {
        assertTrue(ChapterCommentsUiState(gifAvailable = true).canAttachGif)
        assertFalse(ChapterCommentsUiState(gifAvailable = false).canAttachGif)
        assertFalse(ChapterCommentsUiState(gifAvailable = true, attachedGif = gif).canAttachGif)
        assertFalse(ChapterCommentsUiState(gifAvailable = true, target = edit).canAttachGif)
    }

    @Test
    fun openingTheComposerClearsThePreviousAttempt() {
        val previous = ChapterCommentsUiState(
            sendError = UiText.Resource(R.string.error_api_service_unavailable),
            mentions = MentionSuggestionsUiState("A", listOf(mentionSuggestion(1, "Alice"))),
            attachedGif = gif,
        )

        val opened = previous.withComposerOpen(ComposerTarget.Reply(rootId = 2, toPseudo = "Bob"), draft = "@Bob ")

        assertEquals(
            ChapterCommentsUiState(composerOpen = true, target = ComposerTarget.Reply(2, "Bob"), draft = "@Bob "),
            opened,
        )
    }

    @Test
    fun aRefusalReadInItsNoticeIsNotShownAgainAndTheRestStays() {
        val refused = ChapterCommentsUiState(actionError = UiText.Resource(R.string.error_api_service_unavailable),
            highlightedCommentId = 3)

        assertEquals(ChapterCommentsUiState(highlightedCommentId = 3),
            refused.seen(ChapterCommentsAction.ActionErrorShown))
        assertEquals(ChapterCommentsUiState(), refused.copy(actionError = null)
            .seen(ChapterCommentsAction.HighlightShown))
    }

    @Test
    fun closingAnEditForgetsItsDraft() {
        val open = ChapterCommentsUiState(composerOpen = true, draft = "Brouillon", target = edit, gifPickerOpen = true)

        assertEquals(ChapterCommentsUiState(), open.withComposerClosed())
    }

    @Test
    fun closingANewMessageKeepsItsDraftAndItsGifForTheNextOpening() {
        val open = ChapterCommentsUiState(
            composerOpen = true,
            draft = "Brouillon",
            attachedGif = gif,
            gifPickerOpen = true,
            sendError = UiText.Resource(R.string.error_api_service_unavailable),
        )

        val closed = open.withComposerClosed()

        assertEquals(ChapterCommentsUiState(draft = "Brouillon", attachedGif = gif), closed)
        assertTrue(closed.resumesDraft(ChapterCommentsAction.StartNewThread))
    }

    @Test
    fun aKeptReplyResumesOnlyForTheSameMessage() {
        val target = ComposerTarget.Reply(rootId = 2, toPseudo = "Bob")
        val kept = ChapterCommentsUiState(draft = "@Bob merci", target = target)
        val sameReply = ChapterCommentsAction.StartReply(rootId = 2, toUserId = 20, toPseudo = "Bob", mention = true)
        val otherReply = ChapterCommentsAction.StartReply(rootId = 3, toUserId = 20, toPseudo = "Bob", mention = true)

        assertTrue(kept.resumesDraft(sameReply))
        assertFalse(kept.resumesDraft(otherReply))
        assertFalse(kept.resumesDraft(ChapterCommentsAction.StartNewThread))
        assertEquals("@Bob ", kept.afterComposer(otherReply).draft)
        assertEquals("@Bob merci", kept.afterComposer(sameReply).draft)
    }

    @Test
    fun anEmptyKeptDraftDoesNotResume() {
        assertFalse(ChapterCommentsUiState(draft = "  ").resumesDraft(ChapterCommentsAction.StartNewThread))
    }

    @Test
    fun aPublishedReplyClosesTheComposerAndCountsOneMoreMessage() {
        val root = chapterComment(id = 2, body = "Racine")
        val created = chapterComment(id = 3, body = "Réponse")
        val sending = ChapterCommentsUiState(
            threads = listOf(root),
            total = 1,
            composerOpen = true,
            isSending = true,
            draft = "Réponse",
            target = ComposerTarget.Reply(rootId = 2, toPseudo = null),
        )

        val expected = ChapterCommentsUiState(
            threads = listOf(root.copy(replies = listOf(created))),
            total = 2,
            highlightedCommentId = 3,
        )

        assertEquals(expected, sending.withPublished(created, rootId = 2))
    }

    @Test
    fun aSavedEditClosesTheComposerAndReplacesTheMessage() {
        val saved = chapterComment(id = 1, body = "Après").copy(edited = true)
        val sending = ChapterCommentsUiState(
            threads = listOf(edit.comment),
            composerOpen = true,
            isSending = true,
            draft = "Après",
            target = edit,
        )

        val expected = ChapterCommentsUiState(threads = listOf(saved), highlightedCommentId = 1)

        assertEquals(expected, sending.withEdited(saved, rootId = null))
    }

    @Test
    fun aDeletionNeverTakesTheTotalBelowZero() {
        val state = ChapterCommentsUiState(threads = listOf(chapterComment(id = 1)), total = 0)

        assertEquals(ChapterCommentsUiState(threads = emptyList(), total = 0), state.withDeleted(1, rootId = null))
    }

    @Test
    fun theTitleOfTheCommentsShowsTheirCountOnceThereIsOne() {
        assertEquals(UiText.Resource(R.string.reader_passage_title), commentsTitle(0))
        assertEquals(UiText.Plural(R.plurals.reader_comment_count_title, 4), commentsTitle(4))
    }
}
