package com.novelrealm.mobile.app.notify.display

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
    fun aReplySaysWhoAnsweredAndWhere() {
        assertEquals(PushText(UiText.Resource(R.string.inbox_notice_reply_headline, listOf(UiText.Raw("Bob"))),
            UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"),
                UiText.Resource(R.string.notification_chapter_number_short, listOf(UiText.Raw("3")))))),
            text(REPLY))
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
    fun groupedReactionsNameTheLatestReactorAndCountTheOthers() {
        val reaction = REPLY.copy(kind = "REACTION")

        assertEquals(UiText.Resource(R.string.inbox_notice_reaction_one_headline, listOf(UiText.Raw("Bob"))),
            text(reaction).title)
        assertEquals(UiText.Plural(R.plurals.inbox_notice_reaction_many_headline, 1,
            listOf(UiText.Raw("Bob"), 1)), text(reaction.copy(eventCount = 2)).title)
        assertEquals(UiText.Plural(R.plurals.inbox_notice_reaction_many_headline, 4,
            listOf(UiText.Raw("Bob"), 4)),
            text(reaction.copy(eventCount = 5)).title)
    }

    @Test
    fun theLikesOfAPostNameTheLatestAndCountTheOthers() {
        val like = REPLY.copy(kind = "POST_LIKE")

        assertEquals(UiText.Resource(R.string.notification_post_like_title, listOf(UiText.Raw("Bob"))),
            text(like).title)
        assertEquals(UiText.Plural(R.plurals.inbox_notice_like_many_headline, 1,
            listOf(UiText.Raw("Bob"), 1)), text(like.copy(eventCount = 2)).title)
    }

    @Test
    fun aKindThisVersionDoesNotKnowGuessesNothing() {
        val unknown = REPLY.copy(kind = "FUTURE")

        assertEquals(PushText(UiText.Resource(R.string.inbox_notice_generic_headline),
            UiText.Resource(R.string.notification_place_message, listOf(UiText.Raw("Roman"),
                UiText.Resource(R.string.notification_chapter_number_short, listOf(UiText.Raw("3")))))),
            text(unknown))
    }
}
