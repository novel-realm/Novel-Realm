package com.novelrealm.mobile.core.ui.discussion

import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.thread.ThreadComment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class DiscussionTimelineTest {
    private val root = ThreadComment(1, 7, "Alice", null, "Premier")
    private val reply = root.copy(id = 2L, body = "Réponse")
    private val incoming = root.copy(id = 3L, body = "Nouveau")

    @Test
    fun arrivalsWaitForTheReaderWithoutHidingChangesToKnownMessages() {
        val edited = root.copy(body = "Corrigé", replies = listOf(reply))
        val fresh = listOf(incoming, edited)
        val held = heldArrivals(listOf(root), fresh, emptySet())

        assertEquals(setOf(2L, 3L), held)
        assertEquals(listOf(edited.copy(replies = emptyList())), visibleDiscussion(fresh, held, null, true))
        assertEquals(fresh, visibleDiscussion(fresh, emptySet(), null, true))
        assertEquals(setOf(2L), heldArrivals(fresh, listOf(edited), held))
    }

    @Test
    fun aMessageOlderThanAKnownOneWasUncoveredAndDidNotArrive() {
        val uncovered = listOf(incoming, root.copy(replies = listOf(reply)))

        assertEquals(emptySet<Long>(), heldArrivals(listOf(incoming), uncovered, emptySet()))
    }

    @Test
    fun aDeletedRootIsNeverANewMessageAndOnlyAppearsWithAVisibleReply() {
        val marker = root.copy(deleted = true, replies = listOf(reply))
        val fresh = listOf(marker)
        val held = heldArrivals(emptyList(), fresh, emptySet())

        assertEquals(setOf(reply.id), held)
        assertEquals(emptyList<ThreadComment>(), visibleDiscussion(fresh, held, null, true))
        assertEquals(fresh, visibleDiscussion(fresh, emptySet(), null, true))
    }

    @Test
    fun aLocalReplyOrEditOccupiesTheOriginalThreadAndDisappearsOnFailure() {
        val fresh = listOf(root.copy(replies = listOf(reply)))
        val pending = pendingComment(" Ma réponse ", AvatarIdentity(null, "Moi", null), null)
        val sending = visibleDiscussion(fresh, emptySet(), PendingComment(root.id, pending), false)
        val edit = PendingComment(root.id, reply.copy(body = "Modification", sending = true))

        assertEquals(listOf(reply, pending), sending.single().replies)
        assertEquals(listOf(edit.message), visibleDiscussion(fresh, emptySet(), edit, true).single().replies)
        assertEquals(fresh, visibleDiscussion(fresh, emptySet(), null, true))
    }

    @Test
    fun aThreadNeitherHeldNorWrittenToKeepsItsInstance() {
        val answered = root.copy(replies = listOf(reply))
        val other = root.copy(id = 4L, replies = listOf(incoming))
        val threads = listOf(answered, other)
        val post = PendingComment(root.id, pendingComment("Ma réponse", AvatarIdentity(null, "Moi", null), null))

        val shown = visibleDiscussion(threads, setOf(3L), post, true)

        assertNotSame(answered, shown[0])
        assertNotSame(other, shown[1])
        assertSame(answered, visibleDiscussion(threads, emptySet(), null, true)[0])
        assertSame(other, visibleDiscussion(threads, emptySet(), post, true)[1])
    }

    @Test
    fun anUnchangedThreadKeepsItsPreviousInstanceAndAChangedOneTakesTheNewOne() {
        val previous = listOf(root, incoming)
        val voted = incoming.copy(likeCount = 1)

        val next = listOf(root.copy(), voted).reusing(previous)

        assertSame(root, next[0])
        assertSame(voted, next[1])
        assertEquals(listOf(reply), listOf(reply).reusing(emptyList()))
    }
}
