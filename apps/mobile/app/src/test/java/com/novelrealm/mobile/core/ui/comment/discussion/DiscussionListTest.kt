package com.novelrealm.mobile.core.ui.comment.discussion

import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.EmojiTallyResponse
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import com.novelrealm.mobile.core.ui.comment.thread.ThreadReaction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscussionListTest {

    private val lonelyRoot = chapterComment(id = 1, body = "Seul").toThreadComment()
        .copy(userId = 10, pseudo = "Alice", mine = true)
    private val reply = chapterComment(id = 21, body = "Réponse").toThreadComment().copy(userId = 30, pseudo = "Carole")
    private val answeredRoot =
        chapterComment(id = 2, body = "Racine").toThreadComment()
            .copy(userId = 20, pseudo = "Bob", replies = listOf(reply))
    private val threads = listOf(lonelyRoot, answeredRoot)

    @Test
    fun theNextPageSkipsTheThreadsAlreadyShown() {
        val next = listOf(answeredRoot, chapterComment(id = 3).toThreadComment())

        assertEquals(listOf(1L, 2L, 3L), threads.withNextPage(next).map { it.id })
    }

    @Test
    fun aNewThreadGoesFirstAndAReplyEndsItsThread() {
        val created = chapterComment(id = 4, body = "Nouveau").toThreadComment()

        val newThreads = threads.withCreated(created, rootId = null, order = CommentOrder.Newest)
        val answered = threads.withCreated(created, rootId = 2, order = CommentOrder.Newest).single { it.id == 2L }

        assertEquals(listOf(4L, 1L, 2L), newThreads.map { it.id })
        assertEquals(listOf(21L, 4L), answered.replies.map { it.id })
    }

    @Test
    fun mostDiscussedKeepsTheNewestRootFirstAmongTiesWhenRepliesChange() {
        val created = chapterComment(id = 4).toThreadComment()
        val ordered = listOf(answeredRoot, lonelyRoot)

        val opened = ordered.withCreated(created, rootId = null, CommentOrder.Discussed)
        assertEquals(listOf(2L, 4L, 1L), opened.map { it.id })

        val answered = opened.withCreated(reply.copy(id = 22), rootId = 4, CommentOrder.Discussed)
        assertEquals(listOf(4L, 2L, 1L), answered.map { it.id })

        val state = DiscussionUiState(threads = answered, order = CommentOrder.Discussed)
        assertEquals(listOf(2L, 4L, 1L), state.withDeleted(22).threads.map { it.id })
    }

    @Test
    fun anEditedRootKeepsItsRepliesAndAnEditedReplyIsReplacedInItsThread() {
        val editedRoot = answeredRoot.copy(body = "Corrigé", replies = emptyList(), edited = true)
        val editedReply = reply.copy(body = "Réponse corrigée", edited = true)

        val afterRootEdit = threads.withReplaced(editedRoot, rootId = null).single { it.id == 2L }
        val afterReplyEdit = threads.withReplaced(editedReply, rootId = 2).single { it.id == 2L }

        assertEquals("Corrigé", afterRootEdit.body)
        assertEquals(listOf(reply), afterRootEdit.replies)
        assertEquals(listOf(editedReply), afterReplyEdit.replies)
    }

    @Test
    fun aDeletedRootWithoutRepliesDisappears() {
        assertEquals(listOf(2L), threads.withoutComment(commentId = 1).map { it.id })
    }

    @Test
    fun aDeletedRootKeepsTheRepliesWithoutItsContentAndLeavesWithTheLastReply() {
        val original = answeredRoot.copy(gif = gif("g", "https://gif/g.gif"), likeCount = 4, mine = true)
        val kept = listOf(lonelyRoot, original).withoutComment(commentId = 2)
        val marker = kept.last()

        assertSame(lonelyRoot, kept.first())
        assertTrue(marker.deleted)
        assertNull(marker.userId)
        assertNull(marker.pseudo)
        assertEquals("", marker.body)
        assertNull(marker.gif)
        assertEquals(0L, marker.likeCount)
        assertEquals(listOf(reply), marker.replies)
        assertEquals(listOf(lonelyRoot), kept.withoutComment(commentId = reply.id))
    }

    @Test
    fun aDeletedReplyLeavesItsThread() {
        val thread = threads.withoutComment(commentId = 21).single { it.id == 2L }

        assertEquals(emptyList<ThreadComment>(), thread.replies)
    }

    @Test
    fun aVoteLeavesEveryOtherThreadTheSameInstance() {
        val onReply = threads.withVotes(CommentVotesResponse(commentId = 21, dislikes = 0, likes = 1, myVote = 1))

        assertSame(lonelyRoot, onReply[0])
        assertNotSame(answeredRoot, onReply[1])
    }

    @Test
    fun reactionsAndVotesReachTheMessageTheyConcernAtEitherLevel() {
        val tallies = listOf(EmojiTallyResponse(count = 2, emoji = "🔥"))
        val reactions = CommentReactionsResponse(commentId = 21, myReactions = listOf("🔥"), reactions = tallies)
        val onReply = threads.withReactions(reactions)
        val onRoot = threads.withVotes(CommentVotesResponse(commentId = 1, dislikes = 1, likes = 3, myVote = 1))

        assertEquals(listOf(ThreadReaction("🔥", 2, true)), onReply.single { it.id == 2L }.replies.single().reactions)
        assertEquals(listOf("🔥"), onReply.single { it.id == 2L }.replies.single().myReactions)
        assertEquals(lonelyRoot, onReply.single { it.id == 1L })
        assertEquals(lonelyRoot.copy(likeCount = 3, dislikeCount = 1, myVote = 1), onRoot.single { it.id == 1L })
        assertEquals(answeredRoot, onRoot.single { it.id == 2L })
    }
}
