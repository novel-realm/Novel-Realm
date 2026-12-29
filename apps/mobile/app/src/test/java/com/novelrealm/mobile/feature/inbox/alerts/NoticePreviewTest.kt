package com.novelrealm.mobile.feature.inbox.alerts

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticePreviewTest {
    @Test
    fun aWithheldTextShowsTheSpoilerLineOnlyWhereAPlaceExists() {
        val reply = inboxNotice("bell-5")

        assertEquals(NoticePreview.Text(UiText.Raw("Un passage")), reply.preview())
        assertEquals(NoticePreview.Masked, reply.copy(excerpt = null).preview())
        assertEquals(NoticePreview.None, reply.copy(excerpt = null, chapterId = null).preview())
        assertEquals(NoticePreview.None, inboxNotice("social-4", "NEW_FOLLOWER").preview())
        assertEquals(NoticePreview.None, inboxNotice("bell-4", "NEW_CHAPTER").copy(eventCount = 3).preview())
    }

    @Test
    fun repliesUnderAPostRespectTheIndividualSpoilerMark() {
        val reply = inboxNotice("social-6", "POST_REPLY").copy(postId = 9, novelId = null, chapterId = null)

        assertEquals(NoticePreview.Text(UiText.Raw("Un passage")), reply.preview())
        assertEquals(NoticePreview.Text(UiText.Resource(R.string.ui_preview_spoiler_hidden)),
            reply.copy(excerpt = null).preview())
    }

    @Test
    fun aHeartQuotesTheWordsItIsOnAndNeverCallsThemASpoiler() {
        val heart = inboxNotice("social-6", "POST_LIKE").copy(postId = 9, excerpt = "The best chapter")

        listOf(heart, heart.copy(kind = "POST_COMMENT_REACTION", replyId = 30)).forEach { notice ->
            assertEquals(NoticePreview.Text(UiText.Raw("The best chapter")), notice.preview())
            assertEquals(NoticePreview.None, notice.copy(excerpt = "").preview())
            assertEquals(NoticePreview.None, notice.copy(excerpt = null).preview())
        }
    }

    @Test
    fun publicationLinesUseOnlyTheCurrentExcerptOrTheNovelOfAStandaloneRating() {
        val post = inboxNotice("social-6", "FOLLOWED_POST").copy(postId = 9, excerpt = null)
        val review = post.copy(postId = null, reviewId = 81, novelTitle = "Dracula")

        assertEquals(NoticePreview.Text(UiText.Resource(R.string.ui_preview_spoiler_hidden)), post.preview())
        assertEquals(NoticePreview.Text(UiText.Raw("Dracula")), review.preview())
    }

    @Test
    fun theMetaLineKeepsItsChapterAndTimePartsInOrder() {
        val time = UiText.Raw("relative-time")

        assertEquals(listOf(UiText.Raw("Dune"), UiText.Resource(R.string.common_chapter_number_short, listOf("5")),
            time), inboxNotice("bell-6").metaLine("relative-time"))
        assertEquals(listOf(time), inboxNotice("social-5", "NEW_FOLLOWER").metaLine("relative-time"))
    }

    @Test
    fun aChapterItsSiteDoesNotNumberIsNamedByItsTitleOnceTheServerGivesIt() {
        val interlude = chapterRefResponse(70, ordinal = 4, title = "").copy(number = null)
        val veiled = inboxNotice("bell-7").copy(excerpt = null, chapterRef = interlude)
        val marked = veiled.copy(chapterRef = interlude.copy(title = "The gulls"))
        val numbered = veiled.copy(chapterRef = interlude.copy(number = "3.50".toBigDecimal()))
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("3", "5"))

        assertEquals(UiText.Resource(R.string.ui_chapter_unread_label), veiled.metaLine("")[1])
        assertEquals(UiText.Raw("The gulls"), marked.metaLine("")[1])
        assertEquals(UiText.Resource(R.string.common_chapter_number_short, listOf(decimal)), numbered.metaLine("")[1])
    }
}
