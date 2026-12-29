package com.novelrealm.mobile.app.notify.display

import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.catalog.chapterRefResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Test

private val REPLY = inboxNotice("bell-1").copy(novelTitle = "Roman", chapterNumber = 3)

private fun text(row: com.novelrealm.client.model.SocialNoticeResponse) = pushTextOf(pushMessageOf(row, 7))

class PushTextTest {

    @Test
    fun aReplyNamesTheChapterAsTheReaderKnowsItEvenWhenTheTitleIsWithheld() {
        val chapter = chapterRefResponse(70, 377, "").copy(number = "374.5".toBigDecimal())
        val notice = REPLY.copy(chapterNumber = 377, chapterRef = chapter, excerpt = null)
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("374", "5"))

        assertEquals(UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"),
            UiText.Resource(R.string.common_chapter_number_short, listOf(decimal)))), text(notice).body)
    }

    @Test
    fun aReplySaysWhoAnsweredAndWhere() {
        assertEquals(PushText(UiText.Resource(R.string.inbox_notice_reply_headline, listOf(UiText.Raw("Bob"))),
            UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"),
                UiText.Resource(R.string.common_chapter_number_short, listOf("3"))))),
            text(REPLY))
    }

    @Test
    fun aRenumberedChapterUsesTheNumberSeenInTheReader() {
        val ref = chapterRefResponse(70, 3).copy(number = "3.50".toBigDecimal())
        val decimal = UiText.Resource(R.string.ui_chapter_decimal_label, listOf("3", "5"))
        val chapter = UiText.Resource(R.string.common_chapter_number_short, listOf(decimal))

        assertEquals(UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"), chapter)),
            text(REPLY.copy(chapterRef = ref)).body)
    }

    @Test
    fun aChapterItsSiteDoesNotNumberIsNeverGivenANumberOfItsOwn() {
        val interlude = chapterRefResponse(70, ordinal = 3, title = "").copy(number = null)
        val veiled = text(REPLY.copy(excerpt = null, chapterRef = interlude)).body
        val open = text(REPLY.copy(chapterRef = interlude.copy(title = "The gulls"))).body

        assertEquals(UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"),
            UiText.Resource(R.string.ui_chapter_unread_label))), veiled)
        assertEquals(UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"),
            UiText.Raw("The gulls"))), open)
    }

    @Test
    fun aMentionWithoutActorNorPlaceStillReads() {
        val mention = REPLY.copy(
            kind = "MENTION",
            actorPseudo = null,
            novelTitle = null,
            chapterNumber = null,
        )

        assertEquals(PushText(UiText.Resource(R.string.inbox_notice_mention_headline,
            listOf(UiText.Resource(R.string.inbox_notice_someone_name))), null), text(mention))
    }

    @Test
    fun aHeartSaysTheSentenceOfTheInboxOverTheWordsItIsOn() {
        val heart = inboxNotice("social-21", "POST_COMMENT_REACTION").copy(postId = 14, replyId = 30, eventCount = 3)
        val bobAndOthers = UiText.Plural(R.plurals.common_name_and_others, 2, listOf(UiText.Raw("Bob"), 2))

        assertEquals(PushText(UiText.Plural(R.plurals.inbox_notice_comment_like_headline, 3, listOf(bobAndOthers)),
            UiText.Raw("Un passage")), text(heart))
        assertEquals(PushText(UiText.Plural(R.plurals.inbox_notice_post_like_headline, 3, listOf(bobAndOthers)),
            UiText.Raw("Un passage")), text(heart.copy(kind = "POST_LIKE", replyId = null)))
    }

    @Test
    fun aHeartOfTwoPeopleNamesThemBoth() {
        val ana = SocialActorResponse(avatarUrl = null, id = 15, pseudo = "Ana")
        val hearts = inboxNotice("social-21", "POST_COMMENT_REACTION").copy(postId = 14, replyId = 30, eventCount = 2,
            secondActor = ana)

        assertEquals(UiText.Plural(R.plurals.inbox_notice_comment_like_headline, 2, listOf(
            UiText.Resource(R.string.common_names_pair, listOf(UiText.Raw("Bob"), UiText.Raw("Ana"))))),
            text(hearts).title)
    }

    @Test
    fun aReactionToACommentOfAChapterSaysWhereTheCommentIs() {
        val reaction = text(REPLY.copy(kind = "REACTION"))

        assertEquals(UiText.Plural(R.plurals.inbox_notice_reaction_headline, 1, listOf(UiText.Raw("Bob"))),
            reaction.title)
        assertEquals(text(REPLY).body, reaction.body)
    }

    @Test
    fun publicationPushesNameTheEventButNeverReplaceWithheldWordsWithAnotherExcerpt() {
        val titles = mapOf(
            "FOLLOWED_POST" to R.string.notification_followed_post_title,
            "FOLLOWED_REPLY" to R.string.notification_followed_reply_title,
            "POST_MENTION" to R.string.notification_post_mention_title,
            "POST_COMMENT_REPLY" to R.string.inbox_notice_reply_headline,
            "POST_COMMENT_MENTION" to R.string.notification_post_comment_mention_title,
        )

        titles.forEach { (kind, title) ->
            val notice = inboxNotice("social-21", kind).copy(postId = 14, excerpt = null)
            val expected = PushText(UiText.Resource(title, listOf(UiText.Raw("Bob"))),
                UiText.Resource(R.string.ui_preview_spoiler_hidden))

            assertEquals(expected, text(notice))
            assertEquals(UiText.Raw("Open"), text(notice.copy(excerpt = "Open")).body)
        }
    }

    @Test
    fun aKindThisVersionDoesNotKnowGuessesNothing() {
        val unknown = REPLY.copy(kind = "FUTURE")

        assertEquals(PushText(UiText.Resource(R.string.inbox_notice_generic_headline),
            UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"),
                UiText.Resource(R.string.common_chapter_number_short, listOf("3"))))),
            text(unknown))
    }
}
