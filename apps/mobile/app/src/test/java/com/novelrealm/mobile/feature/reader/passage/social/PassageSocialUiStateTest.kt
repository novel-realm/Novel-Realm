package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.mobile.core.data.comments.discussion.DiscussionHost
import com.novelrealm.mobile.core.data.comments.draft.CommentDraftStore
import com.novelrealm.mobile.core.data.comments.draft.commentDrafts
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.afterComposer
import com.novelrealm.mobile.core.ui.comment.discussion.replyIn
import com.novelrealm.mobile.core.ui.comment.discussion.withComposerClosed
import com.novelrealm.mobile.core.ui.comment.discussion.withDeleted
import com.novelrealm.mobile.core.ui.comment.discussion.withPublished
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.mentionpicker.MentionAutocomplete
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BLOCK = 2

private val Gif = gif(id = "wave", url = "https://gifs.example.org/wave.gif")

class PassageSocialUiStateTest {

    private val input = PassageInput
    private val discussion = DiscussionUiState(input = input, order = CommentOrder.Oldest)

    @Test
    fun aReplayKeepsTheCountWhenThePassageAlreadyShowsTheNewComment() {
        val sent = comment(1).toThreadComment()
        val state = discussion.copy(threads = listOf(sent), total = 1)
        val replay = state.withPublished(sent, null)

        assertEquals(state.total, replay.total)
        assertEquals(state.threads, replay.threads)
    }

    @Test
    fun aReplyKeepsItsTargetWithoutMentioningTheDeletedAuthor() {
        val original = comment(1).copy(userId = 5, pseudo = "Iris", authorDeleted = true).toThreadComment()
        val state = discussion.afterComposer(original.replyIn(2))

        assertEquals(original.id, state.reply?.toCommentId)
        assertEquals("", state.draft)
    }

    @Test
    fun aDraftIsSentWithTextOrWithAGifAlone() {
        assertTrue(discussion.copy(draft = "Superbe").canSend)
        assertTrue(discussion.copy(attachedGif = Gif).canSend)
    }

    @Test
    fun aBlankTooLongOrAlreadySendingDraftIsNotSent() {
        assertFalse(discussion.copy(draft = "  \n").canSend)
        assertFalse(discussion.copy(draft = "x".repeat(PassageRepository.MAX_BODY_LENGTH + 1)).canSend)
        assertFalse(discussion.copy(draft = "Superbe", isSending = true).canSend)
        assertTrue(discussion.copy(draft = "x".repeat(PassageRepository.MAX_BODY_LENGTH)).canSend)
    }

    @Test
    fun closingTheThreadKeepsTheDraftForItsBlockAndTheActivityOfTheChapter() {
        val activity = mapOf(BLOCK to blockActivity(BLOCK, commentCount = 1))
        val open = PassageSocialUiState(activity = activity, threadBlock = BLOCK, discussion = openDraft())

        val closed = open.copy(threadBlock = null, discussion = open.discussion.withComposerClosed())

        assertEquals(activity, closed.activity)
        assertEquals(openDraft().copy(gifPickerOpen = false, mentions = MentionSuggestionsUiState.Closed),
            closed.discussion)
    }

    @Test
    fun reopeningTheSameBlockBringsTheDraftBackAndAnotherBlockStartsEmpty() = runTest {
        var state = discussion
        val host = DiscussionHost(backgroundScope, MutableStateFlow(0), { state }) { state = it(state) }
        val mentions = MentionAutocomplete<Unit>({ _, _ -> ApiResult.Success(emptyList()) }, backgroundScope,
            { Unit }) {}
        val drafts = commentDrafts(null, "chapter-1", backgroundScope, CreatePassageCommentRequest.serializer())
        val store = CommentDraftStore(host, mentions, drafts)
        val first = passageField(BLOCK, null, {}) {}

        store.open(first, sending = false)
        state = openDraft().withComposerClosed()
        store.open(passageField(BLOCK + 1, null, {}) {}, sending = false)
        assertEquals(discussion.copy(myPseudo = "Zoé"), state)

        store.open(first, sending = false)
        assertEquals("@Alice superbe", state.draft)
        assertEquals(Gif, state.attachedGif)
        assertTrue(state.spoiler)
        assertEquals(1L, state.reply?.toCommentId)
    }

    @Test
    fun aSentCommentEmptiesTheDraftCountsOneMoreCommentOnItsBlockAndHighlightsIt() {
        val open = openDraft().copy(isSending = true)
        val sent = open.withPublished(comment(9).toThreadComment(), null)

        assertEquals("", sent.draft)
        assertEquals(null, sent.attachedGif)
        assertFalse(sent.spoiler)
        assertFalse(sent.isSending)
        assertEquals(1L, sent.total)
        assertEquals(9L, sent.highlightedCommentId)
        assertEquals("Zoé", sent.myPseudo)
    }

    @Test
    fun theOpenThreadCountsTheCommentsItsParagraphMarkShows() {
        val activity = mapOf(BLOCK to blockActivity(BLOCK, commentCount = 3))

        assertEquals(3L, PassageSocialUiState(activity = activity, threadBlock = BLOCK).threadCommentCount)
        assertEquals(0L, PassageSocialUiState(activity = activity, threadBlock = BLOCK + 1).threadCommentCount)
        assertEquals(0L, PassageSocialUiState(activity = activity).threadCommentCount)
    }

    @Test
    fun aMovedPassageCountsOnlyTheRemainingRepliesAfterDeletion() {
        val root = comment(1, replies = listOf(comment(2)))
        val state = PassageSocialUiState(threadBlock = NO_BLOCK, moved = MovedPassage(emptyList()),
            orphanedComments = 2, discussion = discussion.copy(total = 2, threads = listOf(root.toThreadComment())))

        val updated = state.withCount(NO_BLOCK, -1).copy(discussion = state.discussion.withDeleted(root.id))

        assertEquals(1L, updated.threadCommentCount)
        assertEquals(1L, updated.orphanedComments)
        assertTrue(updated.activity.isEmpty())
        assertEquals(updated.discussion, updated.discussion.withDeleted(root.id))
    }

    @Test
    fun aReplyToARemovedMessageKeepsItsDraftWithoutSendingToTheRoot() {
        val root = comment(1)
        val open = discussion.copy(threads = listOf(root.toThreadComment()), draft = "Hello",
            target = ComposerTarget.Reply(root.id, root.pseudo))

        val updated = open.withDeleted(root.id)

        assertEquals("Hello", updated.draft)
        assertEquals(true, updated.targetDeleted)
        assertFalse(updated.canSend)
        assertFalse(updated.afterComposer(DiscussionAction.CancelComposer).canSend)
    }

    private fun openDraft() = discussion.copy(
        draft = "@Alice superbe",
        spoiler = true,
        target = ComposerTarget.Reply(1, "Alice"),
        mentions = MentionSuggestionsUiState("Al", listOf(mentionSuggestion(id = 10, pseudo = "Alice"))),
        gifPickerOpen = true,
        attachedGif = Gif,
        myPseudo = "Zoé",
    )
}
