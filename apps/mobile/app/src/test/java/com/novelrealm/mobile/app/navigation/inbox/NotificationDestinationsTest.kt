package com.novelrealm.mobile.app.navigation.inbox

import com.novelrealm.mobile.app.shell.ShellPlace
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.data.catalog.novelRefResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.feature.download.queue.DownloadQueueRoute
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.feature.inbox.overview.InboxRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.review.overview.ReviewsRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import org.junit.Assert.assertEquals
import org.junit.Test

private val novel = CommunityNovel(7)

class NotificationDestinationsTest {
    @Test
    fun aPushOfACommentLeadsToItsPassageOrToTheDiscussionUnderTheChapter() {
        val row = inboxNotice("bell-1")
        val passage = row.copy(commentKind = "PASSAGE_COMMENT", blockIndex = 4)

        assertEquals(CommunityChapter(novel, 70, block = 4, commentId = 12),
            destinationOf(PushTarget(1, notice = passage)))
        assertEquals(CommunityChapter(novel, 70, commentId = 12, openComments = true),
            destinationOf(PushTarget(1, notice = row)))
    }

    @Test
    fun aPushCarriesTheCurrentLocators() {
        val novelRef = novelRefResponse(7)
        val chapterRef = chapterRefResponse(70, 3)
        val row = inboxNotice("bell-1").copy(novelRef = novelRef, chapterRef = chapterRef)

        assertEquals(CommunityChapter(CommunityNovel(7, novelRef), 70, chapterRef, commentId = 12, openComments = true),
            destinationOf(PushTarget(1, notice = row)))
    }

    @Test
    fun aPushWithoutItsChapterNeverFallsBackToAnotherDestination() {
        assertEquals(null, destinationOf(PushTarget(30, notice = inboxNotice("bell-30").copy(chapterId = null))))
        assertEquals(null, destinationOf(PushTarget(30)))
    }

    @Test
    fun aPushOfThePhoneItselfOrOfAConversationOpensItsRouteAtOnce() {
        assertEquals(ReaderRoute(10), destinationOf(PushTarget(0, novelId = 1, chapterId = 10, profile = "7")))
        assertEquals(NovelRoute(1, fromSource = false), destinationOf(PushTarget(0, novelId = 1, profile = "7")))
        assertEquals(ConversationRoute(5, memberId = 14),
            destinationOf(PushTarget(30, conversationId = 5, peerId = 14)))
    }

    @Test
    fun aReplyAndAReactionLeadToTheVeryReplyAndMessage() {
        val reply = inboxNotice("social-30", "POST_REPLY").copy(postId = 9, replyId = 15)
        val reaction = inboxNotice("social-31", "DM_REACTION").copy(conversationId = 9, messageId = 130)

        assertEquals(PostRoute(9, replyId = 15), destinationOf(PushTarget(30, notice = reply)))
        assertEquals(ConversationRoute(9, memberId = 14, messageId = 130),
            destinationOf(PushTarget(31, notice = reaction)))
        assertEquals(PostRoute(9),
            destinationOf(PushTarget(32, notice = reply.copy(kind = "POST_LIKE", replyId = null))))
    }

    @Test
    fun aPublicationTargetsThePostItsCommentOrTheOriginalRating() {
        val post = inboxNotice("social-50", "FOLLOWED_POST").copy(postId = 9, replyId = null)
        val review = post.copy(postId = null, reviewId = 12)

        assertEquals(ReviewsRoute(7, reviewId = 12, novelTitle = "Dune"),
            destinationOf(PushTarget(1, notice = review)))
        assertEquals(PostRoute(9), destinationOf(PushTarget(1, notice = post)))
        assertEquals(PostRoute(9), destinationOf(PushTarget(1, notice = post.copy(kind = "POST_MENTION"))))

        listOf("POST_COMMENT_REPLY", "POST_COMMENT_MENTION", "POST_COMMENT_REACTION", "FOLLOWED_REPLY").forEach {
            val comment = post.copy(kind = it, replyId = 15)

            assertEquals(PostRoute(9, replyId = 15), destinationOf(PushTarget(1, notice = comment)))
        }
    }

    @Test
    fun anAlertAboutSeveralThingsLeadsToTheirList() {
        val places = mapOf(AlertPlace.Bell to InboxRoute, AlertPlace.Messages to MailboxRoute(),
            AlertPlace.NewChapters to ShellPlace.NewChapters, AlertPlace.DownloadQueue to DownloadQueueRoute,
            AlertPlace.Extensions to ShellPlace.Extensions)

        assertEquals(places, AlertPlace.entries.associateWith { destinationOf(PushTarget.of(it)) })
    }

    @Test
    fun theChapterTheAlertNamedOpensOnlyWithoutARowOfTheServer() {
        val chapter = CommunityChapter(novel, 70, block = 4, commentId = 12)
        val target = PushTarget(30, chapter = chapter)

        assertEquals(chapter, destinationOf(target))
        assertEquals(PostRoute(9),
            destinationOf(target.copy(notice = inboxNotice("social-30", "POST_LIKE").copy(postId = 9))))
    }
}
