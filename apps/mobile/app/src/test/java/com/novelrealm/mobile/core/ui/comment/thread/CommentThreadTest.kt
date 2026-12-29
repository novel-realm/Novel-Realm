package com.novelrealm.mobile.core.ui.comment.thread

import com.novelrealm.client.model.Target
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.message.commentMenuItems
import com.novelrealm.mobile.core.ui.comment.message.reactions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CommentThreadTest {

    private val root = ThreadComment(id = 1, userId = 1, pseudo = "Alice", avatarUrl = null, body = "Racine")
    private val myReply =
        ThreadComment(id = 2, userId = 2, pseudo = "Bob", avatarUrl = null, body = "Réponse", mine = true)

    @Test
    fun theTogglePagesTheRepliesByFiveThenTenThenFoldsThemAll() {
        assertEquals(UiText.Plural(R.plurals.ui_thread_show_count, 1), ReplyPaging(total = 1, shown = 0).label)
        assertEquals(UiText.Plural(R.plurals.ui_thread_show_count, 18), ReplyPaging(total = 18, shown = 0).label)
        assertEquals(5, ReplyPaging(total = 18, shown = 0).next())
        assertEquals(UiText.Plural(R.plurals.ui_thread_more_count, 13), ReplyPaging(total = 18, shown = 5).label)
        assertEquals(15, ReplyPaging(total = 18, shown = 5).next())
        assertEquals(UiText.Plural(R.plurals.ui_thread_more_count, 1), ReplyPaging(total = 16, shown = 15).label)
        assertEquals(18, ReplyPaging(total = 18, shown = 15).next())
        assertEquals(UiText.Resource(R.string.ui_thread_hide_label), ReplyPaging(total = 18, shown = 18).label)
        assertEquals(0, ReplyPaging(total = 18, shown = 18).next())
    }

    @Test
    fun boundActionsHandTheReadersOwnMessageAndItsRootToTheThreadActions() {
        val received = mutableListOf<String>()
        val actions = CommentThreadActions(
            onReply = { target, root -> received += "reply ${target.id} in ${root.id}" },
            onDelete = { comment, root -> received += "delete ${comment.id} in ${root.id}" },
            onOpenUser = { userId -> received += "open $userId" },
            onEdit = { comment, root -> received += "edit ${comment.id} in ${root.id}" },
            feedback = ThreadFeedback.Reading(onToggle = { id, emoji -> received += "react $emoji on $id" }),
            onVote = { comment, root, value -> received += "vote $value on ${comment.id} in ${root.id}" },
        )

        val bound = actions.boundTo(myReply, root)
        bound.onReply()
        bound.onDelete?.invoke()
        bound.onOpenUser(7)
        bound.onEdit?.invoke()
        bound.reading?.reactions(myReply)?.onPick?.invoke("🔥")
        bound.onVote?.invoke(-1)

        assertEquals(
            listOf(
                "reply 2 in 1",
                "delete 2 in 1",
                "open 7",
                "edit 2 in 1",
                "react 🔥 on 2",
                "vote -1 on 2 in 1",
            ),
            received,
        )
    }

    @Test
    fun theDeletedRootOffersNoActionsAndTheReplyStillAcceptsReplies() {
        val marker = root.copy(deleted = true, replies = listOf(myReply))
        val targets = mutableListOf<Long>()
        val actions = CommentThreadActions(
            onReply = { target, _ -> targets += target.id },
            onDelete = { _, _ -> },
            onOpenUser = {},
            onSeen = {},
            feedback = ThreadFeedback.Reading(onToggle = { _, _ -> }),
            onVote = { _, _, _ -> },
        )

        val bound = actions.boundTo(marker, marker)
        bound.onReply()
        actions.boundTo(myReply, marker).onReply()

        assertEquals(listOf(myReply.id), targets)
        assertEquals(0, commentMenuItems(marker, bound, Int::toString) {}.size)
        assertNull(bound.onSeen)
        assertNull(bound.reading?.onToggle)
        assertNull(bound.onVote)
    }

    @Test
    fun onlyTheAuthorOfAMessageMayEditOrDeleteIt() {
        val actions = CommentThreadActions(
            onReply = { _, _ -> },
            onDelete = { _, _ -> },
            onOpenUser = {},
            onEdit = { _, _ -> },
        )

        val bound = actions.boundTo(root, root)

        assertNull(bound.onEdit)
        assertNull(bound.onDelete)
    }

    @Test
    fun aPostOwnerCanRemoveAnotherMembersReplyWithoutEditingIt() {
        val removed = mutableListOf<Long>()
        val actions = CommentThreadActions(
            onReply = { _, _ -> },
            onDelete = { message, _ -> removed += message.id },
            onOpenUser = {},
            onEdit = { _, _ -> },
            reportKind = Target.REPLY,
        )

        val other = root.copy(mayRemove = true)
        val bound = actions.boundTo(other, root)
        bound.onDelete?.invoke()

        assertEquals(Target.REPLY, bound.reportKind)
        assertEquals(listOf(other.id), removed)
        assertNull(bound.onEdit)
        assertNull(actions.boundTo(myReply.copy(mayRemove = false), root).onDelete)
    }

    @Test
    fun anActionTheSurfaceDoesNotOfferStaysAbsent() {
        val actions = CommentThreadActions(onReply = { _, _ -> }, onDelete = null, onOpenUser = {})

        val bound = actions.boundTo(myReply, root)

        assertNull(bound.onEdit)
        assertNull(bound.onDelete)
        assertNull(bound.reading?.onToggle)
        assertNull(bound.onVote)
    }

    @Test
    fun theMenuLeavesReactingAndDislikingToTheMessageItself() {
        val actions = CommentThreadActions(
            onReply = { _, _ -> },
            onDelete = { _, _ -> },
            onOpenUser = {},
            onEdit = { _, _ -> },
            feedback = ThreadFeedback.Reading(onToggle = { _, _ -> }),
            onVote = { _, _, _ -> },
        ).boundTo(myReply, root)

        val labels = commentMenuItems(myReply, actions, Int::toString) {}.map { it.label.toInt() }

        assertEquals(listOf(R.string.ui_comment_reply_label, R.string.ui_comment_copy_text_label, R.string.common_edit,
            R.string.common_delete), labels)
    }

    @Test
    fun aVoteFromTheServerLandsOnTheReplyItConcerns() {
        val thread = root.copy(replies = listOf(myReply))
        val before = requireNotNull(thread.votesOf(myReply.id))

        val updated = thread.withVotes(before.copy(likes = 3, dislikes = 1, myVote = -1))

        val reply = updated.replies.single()
        assertEquals(Triple(3L, 1L, -1), Triple(reply.likeCount, reply.dislikeCount, reply.myVote))
        assertEquals(0L, updated.likeCount)
    }
}
