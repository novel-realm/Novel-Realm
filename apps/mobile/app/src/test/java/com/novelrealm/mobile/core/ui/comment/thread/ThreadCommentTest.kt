package com.novelrealm.mobile.core.ui.comment.thread

import com.novelrealm.client.model.EmojiTallyResponse
import com.novelrealm.client.model.MentionResponse
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val ROOT_AUTHOR = 1L
private const val REPLY_AUTHOR = 2L
private const val THIRD_READER = 3L

class ThreadCommentTest {

    @Test
    fun aChapterCommentKeepsItsRepliesAndMarksTheReactionsOfTheReader() {
        val comment = chapterComment(id = 10).copy(
            userId = ROOT_AUTHOR,
            pseudo = "Alice",
            body = null,
            edited = true,
            reactions = listOf(
                EmojiTallyResponse(count = 3, emoji = "🔥"),
                EmojiTallyResponse(count = 1, emoji = "😂"),
            ),
            myReactions = listOf("😂"),
            likes = 4,
            dislikes = 1,
            myVote = -1,
            replies = listOf(chapterComment(id = 11, body = "Oui")),
        )

        val thread = comment.toThreadComment()

        assertEquals("", thread.body)
        assertEquals(false, thread.deleted)
        assertEquals(true, thread.edited)
        assertEquals(
            listOf(ThreadReaction("🔥", 3, mine = false), ThreadReaction("😂", 1, mine = true)),
            thread.reactions,
        )

        assertEquals(4L, thread.likeCount)
        assertEquals(1L, thread.dislikeCount)
        assertEquals(-1, thread.myVote)
        assertEquals(listOf(11L), thread.replies.map { it.id })
        assertEquals("Oui", thread.replies.single().body)
    }

    @Test
    fun revealingAChapterRootLeavesOnlyTheAnswersOwnMark() {
        val answer = chapterComment(id = 2).copy(mine = false, spoiler = true, ownSpoiler = false)
        val root = chapterComment(id = 1).copy(mine = false, spoiler = true, replies = listOf(answer))
        val thread = root.toThreadComment()

        assertEquals(NrVeilReason.Marked, thread.veil(revealed = false))
        assertNull(thread.veil(revealed = true))
        assertNull(thread.replies.single().veil(revealed = false))
        assertEquals(NrVeilReason.Marked, answer.copy(ownSpoiler = true).toThreadComment().veil(false))
        assertNull(root.copy(mine = true).toThreadComment().veil(revealed = false))
    }

    @Test
    fun bothKindsOfDeletedRootHideTheirAuthorsAndLeaveTheReplyWithItsOwnSpoilerState() {
        val chapter = chapterComment(id = 1, body = "Original").copy(deleted = true, mine = true, likes = 4,
            replies = listOf(chapterComment(id = 2, body = "Reply")))
        val passage = passageComment(id = 1, body = "Original").copy(deleted = true, userId = 0, spoiler = true,
            replies = listOf(passageComment(id = 2, body = "Reply").copy(spoiler = true)))

        val passageRoot = passage.toThreadComment()
        listOf(chapter.toThreadComment() to false, passageRoot to true).forEach { (root, marked) ->
            assertEquals(ThreadComment(1, null, null, null, "", createdAt = root.createdAt, deleted = true,
                spoiler = marked, replies = root.replies), root)
            assertEquals("Reply", root.replies.single().body)
            assertNull(root.votesOf(root.id))
        }

        assertEquals(true, passageRoot.replies.single().spoiler)
    }

    @Test
    fun deletingTheAuthorKeepsBothKindsOfCommentAndTheirReplies() {
        val chapter = chapterComment(id = 1, body = "Original").copy(
            authorDeleted = true,
            pseudo = "Alice",
            replies = listOf(chapterComment(id = 2, body = "Reply")),
        )

        val passage = passageComment(id = 3, body = "Excerpt").copy(authorDeleted = true, pseudo = "Alice")

        val root = chapter.toThreadComment()
        val note = passage.toThreadComment()

        assertEquals(AvatarIdentity.Deleted, root.author)
        assertEquals(false, root.deleted)
        assertEquals("Original", root.body)
        assertEquals("Reply", root.replies.single().body)
        assertEquals(AvatarIdentity.Deleted, note.author)
        assertEquals(false, note.deleted)
        assertEquals("Excerpt", note.body)
    }

    @Test
    fun aPassageCommentKeepsItsSpoilerFlag() {
        val comment = passageComment(id = 20, body = "Il meurt").copy(spoiler = true, myReactions = listOf("😢"))

        val thread = comment.toThreadComment()

        assertEquals(true, thread.spoiler)
        assertEquals("Il meurt", thread.body)
        assertEquals(false, thread.deleted)
    }

    @Test
    fun aReplyAimedAtSomeoneElseThanTheRootNamesThatPerson() {
        val reply = reply(mention = MentionResponse(handle = "carole", pseudo = "Carole", userId = THIRD_READER))

        assertEquals("Carole", replyTargetOf(reply, root()))
    }

    @Test
    fun onlyAnAddressAtTheStartNamesAnotherReaderRegardlessOfMentionOrder() {
        val address = MentionResponse(handle = "Carole", pseudo = "New name", userId = THIRD_READER)
        val other = MentionResponse(handle = "Nox", pseudo = "Nox", userId = 4L)
        val plain = reply(other).copy(body = "I agree with @Nox")
        val directed = plain.copy(body = "@Carole I agree with @Nox", mentions = listOf(other, address))

        assertNull(replyTargetOf(plain, root()))
        assertEquals("New name", replyTargetOf(directed, root()))
    }

    @Test
    fun aReplyToADeletedAccountDoesNotRepeatTheOldHandle() {
        val reply = reply(mention = MentionResponse(handle = "carole", pseudo = "", userId = THIRD_READER))

        assertNull(replyTargetOf(reply, root()))
    }

    @Test
    fun aReplyToTheRootAuthorOrToItselfGetsNoLabel() {
        val toRoot = reply(mention = MentionResponse(handle = "alice", pseudo = "Alice", userId = ROOT_AUTHOR))
        val toItself = reply(mention = MentionResponse(handle = "bob", pseudo = "Bob", userId = REPLY_AUTHOR))
        val withoutMention = reply(mention = null)

        assertNull(replyTargetOf(toRoot, root()))
        assertNull(replyTargetOf(toItself, root()))
        assertNull(replyTargetOf(withoutMention, root()))
    }

    @Test
    fun onlyAReplyToAnotherReaderWhoIsStillThereMentionsThem() {
        val reply = reply(mention = null)

        assertEquals(reply.author, reply.mentionedOnReply(root = false))
        assertNull(root().mentionedOnReply(root = true))
        assertNull(reply.copy(mine = true).mentionedOnReply(root = false))
        assertNull(reply.copy(deleted = true).mentionedOnReply(root = false))
        assertNull(reply.copy(authorDeleted = true).mentionedOnReply(root = false))
        assertNull(reply.copy(pseudo = " ").mentionedOnReply(root = false))
    }

    @Test
    fun highlightingMarksTheRootOrTheOneReplyNamed() {
        val thread = root().copy(replies = listOf(reply(mention = null)))

        assertEquals(true, thread.highlighting(1).highlighted)
        assertEquals(listOf(true), thread.highlighting(2).replies.map { it.highlighted })
        assertEquals(false, thread.highlighting(2).highlighted)
        assertEquals(thread, thread.highlighting(null))
    }

    private fun root() =
        ThreadComment(id = 1, userId = ROOT_AUTHOR, pseudo = "Alice", avatarUrl = null, body = "Racine")

    private fun reply(mention: MentionResponse?) = ThreadComment(
        id = 2,
        userId = REPLY_AUTHOR,
        pseudo = "Bob",
        avatarUrl = null,
        body = mention?.let { "@${it.handle} Réponse" } ?: "Réponse",
        mentions = listOfNotNull(mention),
    )
}
