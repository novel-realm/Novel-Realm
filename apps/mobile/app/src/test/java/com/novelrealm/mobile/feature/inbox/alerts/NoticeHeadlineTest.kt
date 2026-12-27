package com.novelrealm.mobile.feature.inbox.alerts

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.data.inbox.NoticeHeadline
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import org.junit.Assert.assertEquals
import org.junit.Test

class NoticeHeadlineTest {
    @Test
    fun aReplyAndAMentionKeepTheActorInAStyledArgument() {
        val actor = UiText.Raw("Bob")

        val reply = NoticeHeadline(UiText.Resource(R.string.inbox_notice_reply_headline, listOf(actor)),
            listOf(actor))

        assertEquals(reply, single(inboxNotice("bell-1")).headline())
        assertEquals(NoticeHeadline(UiText.Resource(R.string.inbox_notice_mention_headline,
            listOf(UiText.Resource(R.string.inbox_notice_someone_name))),
            listOf(UiText.Resource(R.string.inbox_notice_someone_name))),
            single(inboxNotice("bell-2", "MENTION").copy(actorPseudo = " ")).headline())
    }

    @Test
    fun aGroupNamesTwoPeopleOrTheLatestAndHowManyOthers() {
        val lea = inboxNotice("bell-3", "REACTION").copy(actorId = 1, actorPseudo = "Léa")
        val marc = lea.copy(id = "bell-2", actorId = 2, actorPseudo = "Marc")
        val leaText = UiText.Raw("Léa")
        val marcText = UiText.Raw("Marc")

        assertEquals(headline(R.string.inbox_notice_reaction_one_headline, leaText), single(lea).headline())
        assertEquals(NoticeHeadline(UiText.Resource(R.string.inbox_notice_reaction_two_headline,
            listOf(leaText, marcText)), listOf(leaText, marcText)), NoticeGroup(listOf(lea, marc)).headline())
        assertEquals(NoticeHeadline(UiText.Plural(R.plurals.inbox_notice_reaction_many_headline, 1,
            listOf(leaText, 1)), listOf(leaText)), single(lea.copy(eventCount = 2)).headline())
        assertEquals(NoticeHeadline(UiText.Plural(R.plurals.inbox_notice_reaction_many_headline, 2,
            listOf(leaText, 2)), listOf(leaText)),
            NoticeGroup(listOf(lea.copy(eventCount = 3), marc.copy(eventCount = 2))).headline())
    }

    @Test
    fun theLikesOfAPostNameTwoPeopleOrTheLatestAndHowManyOthers() {
        val lea = inboxNotice("social-3", "POST_LIKE").copy(actorId = 1, actorPseudo = "Léa")
        val marc = lea.copy(id = "social-2", actorId = 2, actorPseudo = "Marc")
        val leaText = UiText.Raw("Léa")
        val marcText = UiText.Raw("Marc")

        assertEquals(headline(R.string.notification_post_like_title, leaText), single(lea).headline())
        assertEquals(NoticeHeadline(UiText.Resource(R.string.inbox_notice_like_two_headline,
            listOf(leaText, marcText)), listOf(leaText, marcText)), NoticeGroup(listOf(lea, marc)).headline())
        assertEquals(NoticeHeadline(UiText.Plural(R.plurals.inbox_notice_like_many_headline, 1,
            listOf(leaText, 1)), listOf(leaText)), single(lea.copy(eventCount = 2)).headline())
        assertEquals(NoticeHeadline(UiText.Plural(R.plurals.inbox_notice_like_many_headline, 3,
            listOf(leaText, 3)), listOf(leaText)), single(lea.copy(eventCount = 4)).headline())
    }

    @Test
    fun followEventsUseTheirOwnLocalizedHeadlineResources() {
        val follower = inboxNotice("social-1", "NEW_FOLLOWER")
        val bob = UiText.Raw("Bob")
        val ann = UiText.Raw("Ann")

        assertEquals(headline(R.string.inbox_notice_follower_one_headline, bob), single(follower).headline())
        assertEquals(NoticeHeadline(UiText.Resource(R.string.inbox_notice_follower_two_headline, listOf(bob, ann)),
            listOf(bob, ann)), NoticeGroup(listOf(follower, follower.copy(id = "social-0", actorId = 15,
                actorPseudo = "Ann"))).headline())
        assertEquals(headline(R.string.inbox_notice_request_headline, bob),
            single(inboxNotice("social-2", "FOLLOW_REQUEST")).headline())
        assertEquals(headline(R.string.inbox_notice_accepted_headline, bob),
            single(inboxNotice("social-3", "FOLLOW_REQUEST_ACCEPTED")).headline())
    }

    @Test
    fun aNewChapterFromAnOlderServerAndUnknownKindsStayNeutral() {
        val chapter = inboxNotice("bell-4", "NEW_CHAPTER").copy(novelTitle = "Les Marées", chapterNumber = 12)
        val generic = NoticeHeadline(UiText.Resource(R.string.inbox_notice_generic_headline))

        assertEquals(generic, single(chapter).headline())
        assertEquals(NoticePreview.None, chapter.preview())
        assertEquals(NoticePreview.None, chapter.copy(eventCount = 3).preview())
        assertEquals(generic, single(inboxNotice("social-9", "FUTURE")).headline())
    }

    @Test
    fun aWithheldTextShowsTheSpoilerLineOnlyWhereAPlaceExists() {
        val reply = inboxNotice("bell-5")

        assertEquals(NoticePreview.Text(UiText.Raw("Un passage")), reply.preview())
        assertEquals(NoticePreview.Masked, reply.copy(excerpt = null).preview())
        assertEquals(NoticePreview.None, reply.copy(excerpt = null, chapterId = null).preview())
        assertEquals(NoticePreview.None, inboxNotice("social-4", "NEW_FOLLOWER").preview())
    }

    @Test
    fun repliesUnderAPostRespectTheIndividualSpoilerMark() {
        val reply = inboxNotice("social-6", "POST_REPLY").copy(postId = 9, novelId = null, chapterId = null)

        assertEquals(NoticePreview.Text(UiText.Raw("Un passage")), reply.preview())
        assertEquals(NoticePreview.Text(UiText.Resource(R.string.ui_preview_spoiler_hidden)),
            reply.copy(excerpt = null).preview())
        assertEquals(NoticePreview.None, reply.copy(kind = "POST_LIKE").preview())
    }

    @Test
    fun publicationLinesUseOnlyTheCurrentExcerptOrTheNovelOfAStandaloneRating() {
        val post = inboxNotice("social-6", "FOLLOWED_POST").copy(postId = 9, excerpt = null)
        val review = post.copy(postId = null, reviewId = 81, novelTitle = "Dracula")
        val name = UiText.Raw("Bob")

        assertEquals(headline(R.string.notification_followed_post_title, name), single(post).headline())
        assertEquals(NoticePreview.Text(UiText.Resource(R.string.ui_preview_spoiler_hidden)), post.preview())
        assertEquals(headline(R.string.notification_followed_review_title, name), single(review).headline())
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

    private fun single(notice: SocialNoticeResponse) = NoticeGroup(listOf(notice))

    private fun headline(id: Int, actor: UiText) = NoticeHeadline(UiText.Resource(id, listOf(actor)), listOf(actor))
}
