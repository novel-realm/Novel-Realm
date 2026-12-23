package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val BLOCK = 2

private val Gif = gif(id = "wave", url = "https://gifs.example.org/wave.gif")

class PassageSocialUiStateTest {

    @Test
    fun aReplayKeepsTheCountWhenThePassageAlreadyShowsTheNewComment() {
        val sent = comment(1)
        val state = PassageSocialUiState(draftBlock = BLOCK, threadBlock = BLOCK, thread = listOf(sent),
            activity = mapOf(BLOCK to blockActivity(BLOCK, commentCount = 1)))

        val replay = state.afterPost(BLOCK, sent, null)

        assertEquals(state.activity, replay.activity)
        assertEquals(state.thread, replay.thread)
    }

    @Test
    fun aReplyKeepsItsTargetWithoutMentioningTheDeletedAuthor() {
        val original = comment(1).copy(userId = 5, pseudo = "Iris", authorDeleted = true)

        val state = PassageSocialUiState().afterDraft(PassageSocialAction.StartReply(original))

        assertEquals(original, state.replyTo)
        assertEquals("", state.draft)
    }

    @Test
    fun aDraftIsSentWithTextOrWithAGifAlone() {
        assertTrue(PassageSocialUiState(draft = "Superbe").canSend)
        assertTrue(PassageSocialUiState(attachedGif = Gif).canSend)
    }

    @Test
    fun aBlankTooLongOrAlreadySendingDraftIsNotSent() {
        assertFalse(PassageSocialUiState(draft = "  \n").canSend)
        assertFalse(PassageSocialUiState(draft = "x".repeat(PassageRepository.MAX_BODY_LENGTH + 1)).canSend)
        assertFalse(PassageSocialUiState(draft = "Superbe", isSending = true).canSend)
        assertTrue(PassageSocialUiState(draft = "x".repeat(PassageRepository.MAX_BODY_LENGTH)).canSend)
    }

    @Test
    fun closingTheThreadKeepsTheDraftForItsBlockAndTheActivityOfTheChapter() {
        val activity = mapOf(BLOCK to blockActivity(BLOCK, commentCount = 1))
        val open = openDraft().copy(
            activity = activity,
            threadBlock = BLOCK,
            draftBlock = BLOCK,
            thread = listOf(comment(1)),
            highlightedCommentId = 1,
        )

        val closed = open.withThreadClosed()

        val expected = openDraft().copy(
            activity = activity,
            draftBlock = BLOCK,
            mentions = MentionSuggestionsUiState.Closed,
            gifPickerOpen = false,
        )

        assertEquals(expected, closed)
    }

    @Test
    fun reopeningTheSameBlockBringsTheDraftBackAndAnotherBlockStartsEmpty() {
        val closed =
            openDraft().copy(draftBlock = BLOCK, gifPickerOpen = false, mentions = MentionSuggestionsUiState.Closed)

        val same = closed.withThreadOpened(BLOCK, moved = null)
        val other = closed.withThreadOpened(BLOCK + 1, moved = null)

        assertEquals("@Alice superbe", same.draft)
        assertEquals(Gif, same.attachedGif)
        assertTrue(same.threadLoading)

        val empty = PassageSocialUiState(
            threadBlock = BLOCK + 1,
            draftBlock = BLOCK + 1,
            threadLoading = true,
            myPseudo = "Zoé",
        )

        assertEquals(empty, other)
    }

    @Test
    fun aSentCommentEmptiesTheDraftCountsOneMoreCommentOnItsBlockAndHighlightsIt() {
        val open = openDraft().copy(threadBlock = BLOCK, isSending = true)

        val sent = open.withCommentSent(BLOCK, createdId = 9)

        val expected = PassageSocialUiState(
            threadBlock = BLOCK,
            activity = mapOf(BLOCK to blockActivity(BLOCK, commentCount = 1)),
            myPseudo = "Zoé",
            highlightedCommentId = 9,
        )

        assertEquals(expected, sent)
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
            orphanedComments = 2, thread = listOf(root))

        val updated = state.withDeleted(NO_BLOCK, root.id)

        assertEquals(1L, updated.threadCommentCount)
        assertEquals(1L, updated.orphanedComments)
        assertTrue(updated.activity.isEmpty())
        assertEquals(updated, updated.withDeleted(NO_BLOCK, root.id))
    }

    @Test
    fun aReplyToARemovedMessageKeepsItsDraftWithoutSendingToTheRoot() {
        val root = comment(1)
        val open = PassageSocialUiState(threadBlock = BLOCK, thread = listOf(root), draft = "Hello", replyTo = root)

        val updated = open.withDeleted(BLOCK, root.id)

        assertEquals("Hello", updated.draft)
        assertEquals(true, updated.replyTo?.deleted)
        assertFalse(updated.canSend)
        assertFalse(updated.afterDraft(PassageSocialAction.CancelReply).canSend)
    }

    private fun openDraft() = PassageSocialUiState(
        draft = "@Alice superbe",
        spoiler = true,
        replyTo = comment(1),
        mentions = MentionSuggestionsUiState("Al", listOf(mentionSuggestion(id = 10, pseudo = "Alice"))),
        gifPickerOpen = true,
        attachedGif = Gif,
        myPseudo = "Zoé",
    )
}
