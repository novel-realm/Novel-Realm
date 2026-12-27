package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.EmojiTallyResponse
import com.novelrealm.mobile.core.data.account.mentionCandidate
import com.novelrealm.mobile.core.data.discussion.chapterComment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterCommentListTest {

    private val lonelyRoot = chapterComment(id = 1, body = "Seul").copy(userId = 10, pseudo = "Alice", mine = true)
    private val reply = chapterComment(id = 21, body = "Réponse").copy(userId = 30, pseudo = "Carole")
    private val answeredRoot =
        chapterComment(id = 2, body = "Racine").copy(userId = 20, pseudo = "Bob", replies = listOf(reply))
    private val threads = listOf(lonelyRoot, answeredRoot)

    @Test
    fun theNextPageSkipsTheThreadsAlreadyShown() {
        val next = listOf(answeredRoot, chapterComment(id = 3))

        assertEquals(listOf(1L, 2L, 3L), threads.withNextPage(next).map { it.id })
    }

    @Test
    fun aNewThreadGoesFirstAndAReplyEndsItsThread() {
        val created = chapterComment(id = 4, body = "Nouveau")

        val newThreads = threads.withCreated(created, rootId = null)
        val answered = threads.withCreated(created, rootId = 2).single { it.id == 2L }

        assertEquals(listOf(4L, 1L, 2L), newThreads.map { it.id })
        assertEquals(listOf(21L, 4L), answered.replies.map { it.id })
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
        assertEquals(listOf(2L), threads.withoutComment(commentId = 1, rootId = null).map { it.id })
    }

    @Test
    fun aDeletedRootKeepsTheRepliesWithoutItsContentAndLeavesWithTheLastReply() {
        val original = answeredRoot.copy(gifUrl = "https://example.test/g.gif", likes = 4, mine = true)
        val kept = listOf(lonelyRoot, original).withoutComment(commentId = 2, rootId = null)
        val marker = kept.last()

        assertSame(lonelyRoot, kept.first())
        assertTrue(marker.deleted)
        assertNull(marker.userId)
        assertNull(marker.pseudo)
        assertNull(marker.body)
        assertNull(marker.gifUrl)
        assertEquals(0L, marker.likes)
        assertEquals(listOf(reply), marker.replies)
        assertEquals(listOf(lonelyRoot), kept.withoutComment(commentId = reply.id, rootId = original.id))
    }

    @Test
    fun aDeletedReplyLeavesItsThread() {
        val thread = threads.withoutComment(commentId = 21, rootId = 2).single { it.id == 2L }

        assertEquals(emptyList<ChapterCommentResponse>(), thread.replies)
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

        assertEquals(tallies, onReply.single { it.id == 2L }.replies.single().reactions)
        assertEquals(listOf("🔥"), onReply.single { it.id == 2L }.replies.single().myReactions)
        assertEquals(lonelyRoot, onReply.single { it.id == 1L })
        assertEquals(lonelyRoot.copy(likes = 3, dislikes = 1, myVote = 1), onRoot.single { it.id == 1L })
        assertEquals(answeredRoot, onRoot.single { it.id == 2L })
    }

    @Test
    fun participantsLeaveOutTheReaderTombstonesAndRepeats() {
        val tombstone = chapterComment(id = 5).copy(userId = 40, pseudo = "Dan", deleted = true)
        val repeat = chapterComment(id = 6, body = "Encore").copy(userId = 20, pseudo = "Bob")
        val anonymous = chapterComment(id = 7).copy(userId = null, pseudo = "Personne")
        val formerReader = chapterComment(id = 8).copy(userId = 50, pseudo = "Eva", authorDeleted = true)

        val participants = (threads + tombstone + repeat + anonymous + formerReader).participants(limit = 8)

        assertEquals(listOf(mentionCandidate(20, "Bob"), mentionCandidate(30, "Carole")), participants)
    }

    @Test
    fun participantsStopAtTheLimit() {
        val crowd = (1L..12L).map { chapterComment(id = it).copy(userId = it, pseudo = "Lecteur $it") }

        assertEquals((1L..8L).toList(), crowd.participants(limit = 8).map { it.id })
    }
}
