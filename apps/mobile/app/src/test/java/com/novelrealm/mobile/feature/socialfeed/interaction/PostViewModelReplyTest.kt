package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.CursorPageResponseSocialReplyResponse
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import androidx.lifecycle.viewModelScope
import com.novelrealm.mobile.core.ui.paging.NextPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The reply a member writes, and the list of the replies read again. */
internal class PostViewModelReplyTest : PostViewModelTestBase() {
    @Test
    fun aReplySentAsItsPageClosesReachesTheServerAndItsWordsDoNotComeBack() {
        offline = false
        answer = CompletableDeferred()
        model.onAction(PostAction.Read(post.id, true))
        model.onAction(PostAction.WriteReply("draft"))
        model.onAction(PostAction.Reply(post.id, true, "draft"))

        model.viewModelScope.cancel()
        answer?.complete(Unit)

        val reopened = PostViewModel(posts, members.relationships, drafts = drafts)
        reopened.onAction(PostAction.Read(post.id, true))
        assertEquals("", reopened.uiState.value.reply)
    }

    @Test
    fun aResubmittedDraftRecoversTheUnacknowledgedReplyWithoutPostingItTwice() {
        offline = false

        val send = PostAction.Reply(post.id, true, reply.body)
        model.onAction(send)
        model.onAction(send)
        assertEquals(2, submissionKeys.size)
        assertEquals(submissionKeys.first(), submissionKeys.last())
        assertEquals(1, calls.count { it == send })
        assertEquals(listOf(reply), model.uiState.value.replies)
        assertEquals(reply.id, model.uiState.value.sent)
    }

    @Test
    fun aReplyCorrectedAfterAFailureIsTheOneThatLeavesAndEmptiesItsField() {
        offline = false
        model.onAction(PostAction.Read(post.id, true))
        model.onAction(PostAction.WriteReply("fault"))
        model.onAction(PostAction.Reply(post.id, true, "fault"))

        assertEquals("fault", model.uiState.value.reply)
        assertNotNull(model.uiState.value.replyError)
        assertNull(model.uiState.value.failed)

        model.onAction(PostAction.WriteReply("corrected"))
        assertNull(model.uiState.value.replyError)

        val restored = PostViewModel(posts, members.relationships, drafts = drafts)
        restored.onAction(PostAction.Read(post.id, true))
        assertEquals("corrected", restored.uiState.value.reply)

        restored.onAction(PostAction.Reply(post.id, true, "corrected"))
        assertEquals(2, submissionKeys.distinct().size)
        restored.onAction(PostAction.Reply(post.id, true, "corrected"))
        assertEquals("", restored.uiState.value.reply)
    }

    @Test
    fun aRestoredDraftRetriesItsOriginalKeyWithoutCountingTheReplyAgain() {
        offline = false

        val send = PostAction.Reply(post.id, true, reply.body)
        model.onAction(send)

        val restored = PostViewModel(posts, members.relationships, drafts = drafts)
        restored.onAction(PostAction.Read(post.id, true))
        restored.onAction(PostAction.Replies(post.id, true, null))
        restored.onAction(send)

        assertEquals(2, submissionKeys.size)
        assertEquals(submissionKeys.first(), submissionKeys.last())
        assertEquals(listOf(reply), restored.uiState.value.replies)
        assertEquals(1L, restored.uiState.value.post?.replyCount)
        assertEquals(reply.id, restored.uiState.value.sent)
    }

    @Test
    fun aReplayedReplyOlderThanTheLoadedPageIsAlreadyInThePostsCount() {
        val page = PostUiState(post = post.copy(replyCount = 21), replies = listOf(reply), nextPage = NextPage("older"))
        val replay = page.withConfirmedReply(reply.copy(id = 9))

        assertEquals(21L, replay.post?.replyCount)
        assertEquals(9L, replay.sent)
    }

    @Test
    fun aPageReadAgainShowsTheNewRepliesOverTheOlderOnesAndPutsTheFirstInView() {
        offline = false
        laterPage = true
        model.onAction(PostAction.Read(post.id, true))
        model.onAction(PostAction.Replies(post.id, true, null))
        model.onAction(PostAction.Replies(post.id, true, "older"))
        newest = listOf(reply.copy(id = 16))

        model.onAction(PostAction.Refresh(post.id, true))

        val page = model.uiState.value
        assertEquals(listOf(16L, 15L, 9L), page.replies.map { it.id })
        assertEquals(16L, page.landed)
        assertNull(page.nextPage.cursor)
        assertNull(page.sent)
        assertFalse(page.busy)
    }

    @Test
    fun aReplyLeavesWhileTheOlderOnesAreStillOnTheirWay() {
        offline = false
        laterPage = true
        model.onAction(PostAction.Read(post.id, true))
        model.onAction(PostAction.Replies(post.id, true, null))
        olderReplies = CompletableDeferred()
        model.onAction(PostAction.Replies(post.id, true, "older"))
        assertTrue(model.uiState.value.nextPage.loading)

        answer = CompletableDeferred(Unit)
        model.onAction(PostAction.Reply(post.id, true, reply.body))
        assertEquals(reply.id, model.uiState.value.sent)

        olderReplies?.complete(Unit)

        val page = model.uiState.value
        assertEquals(reply.id, page.replies.first().id)
        assertEquals(9L, page.replies.last().id)
        assertFalse(page.nextPage.loading)
    }

    @Test
    fun aPageReadAgainAfterItsFirstRepliesFailedAsksForThemOnceMore() {
        offline = false
        model.onAction(PostAction.Read(post.id, true))
        offline = true
        model.onAction(PostAction.Replies(post.id, true, null))
        assertNotNull(model.uiState.value.nextPage.error)

        offline = false
        model.onAction(PostAction.Refresh(post.id, true))

        val page = model.uiState.value
        assertEquals(NextPage(), page.nextPage)
        assertFalse(page.repliesLoaded)
        assertFalse(page.refreshing)
    }

    @Test
    fun theRetryOfAFailedRefreshReadsTheNewestRepliesToo() {
        openTheFirstPage()
        offline = true
        model.onAction(PostAction.Refresh(post.id, true))

        offline = false
        newest = listOf(received.copy(id = 20))
        model.onAction(requireNotNull(model.uiState.value.failed))

        assertEquals(20L, model.uiState.value.replies.first().id)
        assertNull(model.uiState.value.failed)
    }

    @Test
    fun theReplyOfANotificationIsReachedAmongTheOlderPages() {
        openTheFirstPage()

        model.onAction(PostAction.Reach(post.id, true, reply = 9))

        assertEquals(9L, model.uiState.value.reached)
        assertNull(model.uiState.value.notice)

        model.onAction(PostAction.Reached)
        assertNull(model.uiState.value.reached)
    }

    @Test
    fun aReplyTakenAwaySinceItsNotificationIsSaidMissingWithoutReadingEveryPage() {
        openTheFirstPage()

        val read = calls.size

        model.onAction(PostAction.Reach(post.id, true, reply = 20))

        assertEquals(read, calls.size)
        assertNull(model.uiState.value.reached)
        assertEquals(UiText.Resource(R.string.feed_reply_unreachable_message), model.uiState.value.notice)
    }

    private fun openTheFirstPage() {
        offline = false
        laterPage = true
        model.onAction(PostAction.Read(post.id, true))
        model.onAction(PostAction.Replies(post.id, true, null))
    }

    @Test
    fun aGapBetweenTheNewRepliesAndTheOnesReadDropsTheOlderOnes() {
        val page = PostUiState(post = post, replies = listOf(reply, reply.copy(id = 9)), nextPage = NextPage())
        val far = CursorPageResponseSocialReplyResponse(listOf(reply.copy(id = 40), reply.copy(id = 30)), "next")

        val read = page.withNewest(far)

        assertEquals(listOf(40L, 30L), read.replies.map { it.id })
        assertEquals("next", read.nextPage.cursor)
    }

    @Test
    fun aReplyTheMemberSentDoesNotHideTheOnesThatCameBeforeIt() {
        val read = listOf(reply.copy(id = 50, mine = false), reply.copy(id = 49, mine = false))
        val opened = PostUiState(post = post, replies = read, nextPage = NextPage("older"))
        val page = opened.withConfirmedReply(reply.copy(id = 76))
        val fresh = listOf(reply.copy(id = 77, mine = false), reply.copy(id = 76), reply.copy(id = 75, mine = false))

        val refreshed = page.withNewest(CursorPageResponseSocialReplyResponse(fresh, "before-75"))

        assertEquals(listOf(77L, 76L, 75L), refreshed.replies.map { it.id })
        assertEquals("before-75", refreshed.nextPage.cursor)
    }

    @Test
    fun aReplyWaitingForItsRemovalDoesNotComeBackWithThePage() {
        val pending = PendingCommit(IndexedValue(0, reply), NrNotice("undo", UiText.Raw("Removed")))
        val page = PostUiState(post = post, removingReplies = listOf(pending))

        val read = page.withNewest(CursorPageResponseSocialReplyResponse(listOf(reply), null))

        assertEquals(emptyList<SocialReplyResponse>(), read.replies)
        assertNull(read.landed)
    }
}
