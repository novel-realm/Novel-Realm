package com.novelrealm.mobile.core.data.inbox

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.feature.inbox.feed.inboxNotice
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NoticeHeadlineTest {
    private val kaito = inboxNotice("social-2", "POST_COMMENT_REACTION").copy(actorId = 2, actorPseudo = "Kaito")
    private val nox = kaito.copy(id = "social-1", actorId = 5, actorPseudo = "Nox")

    @Test
    @Config(qualifiers = "fr")
    fun whatSeveralPeopleDidReadsAsOneFrenchSentenceForOneTwoThreeAndMany() {
        assertEquals(listOf("Kaito a aimé votre commentaire", "Kaito et Nox ont aimé votre commentaire",
            "Kaito et 2 autres ont aimé votre commentaire", "Kaito et 41 autres ont aimé votre commentaire"),
            sentences("POST_COMMENT_REACTION"))
        assertEquals(listOf("Kaito a aimé votre publication", "Kaito et Nox ont aimé votre publication",
            "Kaito et 2 autres ont aimé votre publication", "Kaito et 41 autres ont aimé votre publication"),
            sentences("POST_LIKE"))
        assertEquals(listOf("Kaito a réagi à votre commentaire", "Kaito et Nox ont réagi à votre commentaire",
            "Kaito et 2 autres ont réagi à votre commentaire", "Kaito et 41 autres ont réagi à votre commentaire"),
            sentences("REACTION"))
        assertEquals(listOf("Kaito vous suit", "Kaito et Nox vous suivent", "Kaito et 2 autres vous suivent",
            "Kaito et 41 autres vous suivent"), sentences("NEW_FOLLOWER"))
    }

    @Test
    @Config(qualifiers = "en")
    fun whatSeveralPeopleDidReadsAsOneEnglishSentenceForOneTwoThreeAndMany() {
        assertEquals(listOf("Kaito liked your comment", "Kaito and Nox liked your comment",
            "Kaito and 2 others liked your comment", "Kaito and 41 others liked your comment"),
            sentences("POST_COMMENT_REACTION"))
        assertEquals(listOf("Kaito liked your post", "Kaito and Nox liked your post",
            "Kaito and 2 others liked your post", "Kaito and 41 others liked your post"), sentences("POST_LIKE"))
        assertEquals(listOf("Kaito reacted to your comment", "Kaito and Nox reacted to your comment",
            "Kaito and 2 others reacted to your comment", "Kaito and 41 others reacted to your comment"),
            sentences("REACTION"))
        assertEquals(listOf("Kaito followed you", "Kaito and Nox followed you", "Kaito and 2 others followed you",
            "Kaito and 41 others followed you"), sentences("NEW_FOLLOWER"))
    }

    @Test
    @Config(qualifiers = "fr")
    fun someoneNamelessOrGoneStillReadsInTheSentence() {
        assertEquals("Compte supprimé a aimé votre commentaire", sentence(kaito.copy(actorDeleted = true)))
        assertEquals("Quelqu’un a aimé votre commentaire", sentence(kaito.copy(actorId = null, actorPseudo = " ")))
        assertEquals("Kaito et 1 autre ont aimé votre commentaire", sentence(kaito.copy(eventCount = 2)))
    }

    @Test
    fun onlyTheNamesOfTheSentenceStandOut() {
        val names = listOf(UiText.Raw("Kaito"), UiText.Raw("Nox"))

        assertEquals(names, headlineOf(listOf(kaito, nox)).strong)
        assertEquals(names.take(1), headlineOf(listOf(kaito.copy(eventCount = 3), nox)).strong)
        assertEquals(emptyList<UiText>(), headlineOf(listOf(kaito.copy(kind = "FUTURE"))).strong)
    }

    @Test
    @Config(qualifiers = "fr")
    fun theServerNamesTheOtherPersonOfALineOfTwo() {
        val other = SocialActorResponse(avatarUrl = null, id = 5, pseudo = "Nox")
        val pair = kaito.copy(eventCount = 2, secondActor = other)
        val inkwell = kaito.copy(id = "social-0", actorId = 4, actorPseudo = "Inkwell")

        assertEquals("Kaito et Nox ont aimé votre commentaire", sentence(pair))
        assertEquals(listOf(UiText.Raw("Kaito"), UiText.Raw("Nox")), headlineOf(listOf(pair)).strong)
        assertEquals("Kaito et Nox ont aimé votre commentaire", sentence(pair, nox))
        assertEquals("Kaito et 2 autres ont aimé votre commentaire", sentence(pair, inkwell))
    }

    @Test
    @Config(qualifiers = "fr")
    fun aPersonCountsOnceAndTheGroupsOfTheServerAreNeverAddedUp() {
        val again = kaito.copy(id = "social-0")

        assertEquals("Kaito a aimé votre commentaire", sentence(kaito, again))
        assertEquals("Kaito et Nox ont aimé votre commentaire", sentence(kaito.copy(eventCount = 2), nox))
        assertEquals("Kaito et 2 autres ont aimé votre commentaire",
            sentence(kaito.copy(eventCount = 3), nox.copy(eventCount = 2)))
    }

    @Test
    fun theOtherKindsNameTheirOneActor() {
        val bob = UiText.Raw("Bob")
        val post = inboxNotice("social-3", "FOLLOWED_POST").copy(postId = 9)

        mapOf(
            inboxNotice("bell-1", "COMMENT_REPLY") to R.string.inbox_notice_reply_headline,
            inboxNotice("bell-1", "MENTION") to R.string.inbox_notice_mention_headline,
            inboxNotice("social-1", "FOLLOW_REQUEST") to R.string.inbox_notice_request_headline,
            inboxNotice("social-1", "FOLLOW_REQUEST_ACCEPTED") to R.string.inbox_notice_accepted_headline,
            post to R.string.notification_followed_post_title,
            post.copy(postId = null, reviewId = 81) to R.string.notification_followed_review_title,
        ).forEach { (notice, sentence) ->
            assertEquals(NoticeHeadline(UiText.Resource(sentence, listOf(bob)), listOf(bob)),
                headlineOf(listOf(notice)))
        }
    }

    @Test
    fun aKindOfAnotherServerStaysNeutral() {
        val generic = NoticeHeadline(UiText.Resource(R.string.inbox_notice_generic_headline))

        assertEquals(generic, headlineOf(listOf(inboxNotice("bell-4", "NEW_CHAPTER").copy(chapterNumber = 12))))
        assertEquals(generic, headlineOf(listOf(inboxNotice("social-9", "FUTURE"))))
    }

    private fun sentences(kind: String): List<String> {
        val first = kaito.copy(kind = kind)

        return listOf(sentence(first), sentence(first, nox.copy(kind = kind)), sentence(first.copy(eventCount = 3)),
            sentence(first.copy(eventCount = 42)))
    }

    private fun sentence(vararg notices: SocialNoticeResponse): String =
        headlineOf(notices.toList()).text.resolve(ApplicationProvider.getApplicationContext<Context>())
}
