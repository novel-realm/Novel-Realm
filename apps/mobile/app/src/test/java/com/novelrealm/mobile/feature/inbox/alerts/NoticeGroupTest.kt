package com.novelrealm.mobile.feature.inbox.alerts

import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

private val UTC = ZoneOffset.UTC

class NoticeGroupTest {
    @Test
    fun aDeletedActorLeavesTheReplyWithANeutralAvatarAndNoProfile() {
        val row = inboxNotice("bell-7").copy(actorId = 52L, actorPseudo = "Former", actorDeleted = true)
        val group = NoticeGroup(listOf(row))

        assertEquals(AvatarIdentity.Deleted, group.actors.single())
        assertEquals(UiText.Resource(R.string.common_deleted_account_label), group.headline.strong.single())
    }

    @Test
    fun reactionsToOneCommentOnOneDayBecomeOneRowWhereTheNewestStood() {
        val reply = inboxNotice("bell-9")
        val latest = reaction("bell-8", 21, "Léa")
        val other = reaction("bell-7", 21, "Marc").copy(commentId = 99)
        val earlier = reaction("bell-6", 22, "Noé").copy(read = true)

        val groups = groupNotices(listOf(reply, latest, other, earlier), UTC)

        assertEquals(listOf(listOf("bell-9"), listOf("bell-8", "bell-6"), listOf("bell-7")),
            groups.map { group -> group.notices.map { it.id } })
        assertEquals(setOf("bell-8", "bell-6"), groups[1].ids)
        assertFalse(groups[1].read)
    }

    @Test
    fun theHeartsOnACommentOfAPostStayTheOneLineOfTheServer() {
        val heart = reaction("social-3", 21, "Léa").copy(kind = "POST_COMMENT_REACTION", postId = 7, replyId = 12)
        val another = heart.copy(id = "social-2", replyId = 13)
        val chapter = reaction("bell-1", 21, "Léa").copy(commentId = 12)

        assertEquals(listOf(setOf("social-3"), setOf("bell-1"), setOf("social-2")),
            groupNotices(listOf(heart, chapter, another), UTC).map { it.ids })
    }

    @Test
    fun theSameCommentOnAnotherDayAndRepliesAreNeverMerged() {
        val today = reaction("bell-3", 21, "Léa")
        val yesterday = reaction("bell-2", 22, "Marc").copy(createdAt = "2026-12-04T08:00:00Z")
        val replies = listOf(inboxNotice("bell-5"), inboxNotice("bell-4"))

        assertEquals(4, groupNotices(replies + today + yesterday, UTC).size)
    }

    @Test
    fun newFollowersOfOneDayStackTheirAvatarsLatestFirst() {
        val first = follower("social-3", 31, "Léa")
        val second = follower("social-2", 32, "Marc")
        val again = follower("social-1", 31, "Léa")

        val group = groupNotices(listOf(first, second, again), UTC).single()

        assertEquals(listOf("Léa", "Marc"), group.actors.map { it.pseudo })
    }

    @Test
    fun aLineTheServerGivesForTwoPeopleHasBothTheirFaces() {
        val marc = SocialActorResponse(avatarUrl = "/marc.png", id = 22, pseudo = "Marc")
        val line = reaction("bell-1", 21, "Léa").copy(eventCount = 2, secondActor = marc)

        assertEquals(listOf(AvatarIdentity(21, "Léa", null), AvatarIdentity(22, "Marc", "/marc.png")),
            NoticeGroup(listOf(line)).actors)
    }

    private fun reaction(id: String, actor: Long, pseudo: String) =
        inboxNotice(id, "REACTION").copy(actorId = actor, actorPseudo = pseudo)

    private fun follower(id: String, actor: Long, pseudo: String) =
        inboxNotice(id, "NEW_FOLLOWER").copy(actorId = actor, actorPseudo = pseudo, novelId = null, chapterId = null)
}
