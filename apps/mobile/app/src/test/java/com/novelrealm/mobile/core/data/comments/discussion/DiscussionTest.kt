package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.Target
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.ui.comment.discussion.CommentOrder
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionUiState
import com.novelrealm.mobile.core.ui.comment.discussion.replyIn
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.replySnippet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DiscussionTest {
    private val post = FakePostSource()
    private val state = MutableStateFlow(DiscussionUiState())

    private fun TestScope.open(): Discussion<CreateChapterCommentRequest> {
        val tools = DiscussionComposerStore(userRepository(), GifRepository(FakeGifApi()), backgroundScope,
            signedInGifFavorites())
        val host = DiscussionHost(backgroundScope, MutableStateFlow(1), { state.value }, state::update)
        val discussion = Discussion(post, host, tools)
        discussion.open()
        discussion.follow()
        runCurrent()

        return discussion
    }

    @Test
    fun aPostWithoutAChapterFindsANestedReplyAndKeepsTheChosenOrder() = runTest {
        val discussion = open()

        discussion.onAction(DiscussionAction.Reveal(post.reply.id))
        runCurrent()
        assertNull(post.origin.chapterId)
        assertEquals(Target.REPLY, state.value.kind)
        assertEquals(post.reply.id, state.value.highlightedCommentId)
        assertTrue(state.value.threads.last().edited)
        assertTrue(state.value.threads.last().spoiler)
        discussion.onAction(DiscussionAction.ShowReplies(post.other.id, 1))
        assertEquals(1, state.value.replyCounts[post.other.id])
        discussion.onAction(DiscussionAction.ShowReplies(post.other.id, 0))
        assertEquals(0, state.value.replyCounts[post.other.id])

        discussion.onAction(DiscussionAction.Order(CommentOrder.Oldest))
        runCurrent()
        assertEquals(post.other.id, state.value.threads.single().id)
        discussion.onAction(DiscussionAction.LoadMore)
        runCurrent()
        assertEquals(listOf(CommentOrder.Newest to 0, CommentOrder.Newest to 1, CommentOrder.Oldest to 0,
            CommentOrder.Oldest to 1), post.pages)
        assertEquals(listOf(post.other.id, post.mine.id), state.value.threads.map { it.id })
    }

    @Test
    fun aNewCommentDoesNotNotifyTheRecipientOfAnAbandonedReply() = runTest {
        val discussion = open()
        discussion.onAction(DiscussionAction.LoadMore)
        runCurrent()
        discussion.onAction(post.reply.replyIn(post.other.id))
        assertEquals("@Nox ", state.value.draft)
        discussion.onAction(DiscussionAction.CloseComposer)

        discussion.onAction(DiscussionAction.OpenComposer)
        discussion.onAction(DiscussionAction.ChangeDraft("The character is called @Nox here."))
        discussion.onAction(DiscussionAction.Send)
        runCurrent()

        val sent = post.requests.single().first
        assertNull(sent.parentId)
        assertEquals(emptyList<Long>(), sent.mentionedUserIds)
    }

    @Test
    fun closingAnEmptyCommentForgetsWhoWasPickedBeforeTheTextWasErased() = runTest {
        val discussion = open()
        discussion.onAction(DiscussionAction.OpenComposer)
        discussion.onAction(DiscussionAction.ChangeDraft("@"))
        runCurrent()

        val member = state.value.mentions.suggestions.single()
        discussion.onAction(DiscussionAction.PickMention(member))
        discussion.onAction(DiscussionAction.ChangeDraft(""))
        discussion.onAction(DiscussionAction.CloseComposer)

        discussion.onAction(DiscussionAction.OpenComposer)
        discussion.onAction(DiscussionAction.ChangeDraft("The character is called @${member.pseudo} here."))
        discussion.onAction(DiscussionAction.Send)
        runCurrent()

        assertEquals(emptyList<Long>(), post.requests.single().first.mentionedUserIds)
    }

    @Test
    fun answeringAReplyInAMarkedThreadStartsMarkedButTheWriterCanTurnItOff() = runTest {
        val discussion = open()
        discussion.onAction(DiscussionAction.LoadMore)
        runCurrent()
        discussion.onAction(post.reply.replyIn(post.other.id))

        assertTrue(state.value.spoiler)
        assertEquals(UiText.Resource(R.string.ui_preview_spoiler_hidden), state.value.replySnippet())

        discussion.onAction(DiscussionAction.ToggleSpoiler)
        discussion.onAction(DiscussionAction.ChangeDraft("A safe answer"))
        discussion.onAction(DiscussionAction.CloseComposer)
        discussion.onAction(post.reply.replyIn(post.other.id))

        assertFalse(state.value.spoiler)
        discussion.onAction(DiscussionAction.Send)
        runCurrent()
        assertFalse(post.requests.single().first.spoiler == true)
    }

    @Test
    fun aPostUsesItsOwnSuggestionsAndRetriesTheMarkedReplyUnderTheSameKey() = runTest {
        val discussion = open()
        discussion.onAction(DiscussionAction.LoadMore)
        runCurrent()
        discussion.onAction(post.other.replyIn(post.other.id))
        assertTrue(state.value.spoiler)
        assertEquals(UiText.Resource(R.string.ui_preview_spoiler_hidden), state.value.replySnippet())
        discussion.onAction(DiscussionAction.ChangeDraft("@"))
        runCurrent()

        val user = state.value.mentions.suggestions.single()
        assertEquals("Kaito", user.pseudo)
        discussion.onAction(DiscussionAction.PickMention(user))
        discussion.onAction(DiscussionAction.ChangeDraft("@Kaito hello"))
        post.offline = true
        discussion.onAction(DiscussionAction.Send)
        discussion.onAction(DiscussionAction.Send)
        runCurrent()

        assertNotNull(state.value.sendError)
        assertEquals(CreateChapterCommentRequest(body = "@Kaito hello", spoiler = true, parentId = post.other.id,
            mentionedUserIds = listOf(user.id)), post.requests.single().first)
        post.offline = false
        discussion.onAction(DiscussionAction.Send)
        runCurrent()
        assertEquals(post.requests.first(), post.requests.last())
        assertEquals(2, post.requests.size)
        assertTrue(state.value.threads.last().replies.last().spoiler)
        assertFalse(state.value.spoiler)
        assertEquals("", state.value.draft)
    }

    @Test
    fun thePostOwnerCanRemoveAnotherAuthorsMessageAndOnlyEditTheirOwn() = runTest {
        val discussion = open()
        discussion.onAction(DiscussionAction.LoadMore)
        runCurrent()

        discussion.onAction(DiscussionAction.StartEdit(post.other, null))
        assertFalse(state.value.composerOpen)
        discussion.onAction(DiscussionAction.StartEdit(post.other.copy(mine = true), null))
        assertFalse(state.value.composerOpen)
        discussion.onAction(DiscussionAction.StartEdit(post.mine, null))
        discussion.onAction(DiscussionAction.ChangeDraft("After"))
        discussion.onAction(DiscussionAction.ToggleSpoiler)
        discussion.onAction(DiscussionAction.Send)
        runCurrent()

        val edited = state.value.threads.first()
        assertEquals("After", edited.body)
        assertTrue(edited.spoiler)
        assertTrue(edited.edited)

        discussion.onAction(DiscussionAction.Delete(post.reply.id))
        assertTrue(state.value.removals.isEmpty())
        discussion.onAction(DiscussionAction.Delete(post.other.id))
        assertTrue(state.value.withPendingRemovals().threads.last().deleted)
        discussion.onAction(DiscussionAction.FinishRemoval(state.value.removals.single().notice.id, undo = true))
        runCurrent()
        assertFalse(state.value.threads.last().deleted)
        assertTrue(post.removed.isEmpty())

        discussion.onAction(DiscussionAction.Delete(post.other.id))
        discussion.onAction(DiscussionAction.FinishRemoval(state.value.removals.single().notice.id, undo = false))
        runCurrent()
        assertEquals(listOf(post.other.id), post.removed)
        assertEquals(listOf(post.reply), state.value.threads.last().replies)
    }

    @Test
    fun aRefreshStartedBeforeDeletionCannotPutTheCommentBack() = runTest {
        post.roots = listOf(post.other)

        val discussion = open()
        val delay = CompletableDeferred<Unit>()
        post.delayPage = delay
        discussion.refresh()
        runCurrent()

        discussion.onAction(DiscussionAction.Delete(post.other.id))
        discussion.onAction(DiscussionAction.FinishRemoval(state.value.removals.single().notice.id, undo = false))
        runCurrent()
        assertEquals(listOf(post.other.id), post.removed)
        assertTrue(state.value.threads.isEmpty())

        post.roots = listOf(post.mine)
        delay.complete(Unit)
        runCurrent()

        assertEquals(listOf(post.mine), state.value.threads)
        assertEquals(1L, state.value.total)
    }

    @Test
    fun thePostAcceptsHeartsAndLiveChangesButIgnoresEmojiAndDownvotes() = runTest {
        val discussion = open()
        val id = post.mine.id
        discussion.onAction(DiscussionAction.Seen(id))
        discussion.onAction(DiscussionAction.React(id, "🔥"))
        discussion.onAction(DiscussionAction.Vote(id, 1, active = true))
        discussion.onAction(DiscussionAction.Reactors(id))
        runCurrent()
        discussion.onAction(DiscussionAction.Vote(id, -1, active = true))
        runCurrent()
        assertEquals(listOf(id), post.seen)
        assertTrue(state.value.threads.single().myReactions.isEmpty())
        assertEquals(1, state.value.threads.single().myVote)
        assertNull(state.value.reactorsId)

        post.roots = listOf(post.other.copy(id = 19)) + post.roots
        post.changes.emit(null)
        advanceTimeBy(LIVE_QUIET_PERIOD)
        runCurrent()
        assertEquals(setOf(19L), state.value.arrivals)
        discussion.onAction(DiscussionAction.ShowArrivals)
        assertEquals(19L, state.value.highlightedCommentId)
    }

    @Test
    fun closingDuringASendClearsOnlyAConfirmedDraftAndKeepsAFailureForRetry() = runTest {
        val discussion = open()

        for (offline in listOf(false, true)) {
            post.offline = offline
            discussion.onAction(DiscussionAction.OpenComposer)
            discussion.onAction(DiscussionAction.ChangeDraft("Another message"))
            discussion.onAction(DiscussionAction.Send)
            discussion.close()
            runCurrent()
            discussion.open()
            runCurrent()

            assertEquals(if (offline) "Another message" else "", state.value.draft)
            assertEquals(offline, state.value.sendError != null)
            assertFalse(state.value.isSending)
        }
    }
}
