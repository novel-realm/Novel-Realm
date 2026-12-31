package com.novelrealm.mobile.core.data.card.shown

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.QuotePrintResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.prints.image.cardFields
import com.novelrealm.mobile.core.data.card.recipe.CardRange
import com.novelrealm.mobile.core.data.card.recipe.CardRatio
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.card.recipe.CardText
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.sendto.SendItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShownCardTest {
    private val post = socialPost(8, kind = SocialPostKind.QUOTE, text = "Caption").run {
        copy(content = content?.copy(quotedText = "The sea withdrew.", quoteId = 5),
            book = PostBookResponse(author = null, chapterId = 12, chapterNumber = 6, chapterTitle = "Half",
                coverImageUrl = null, novelId = 3, title = "Tides", novelRef = null,
                chapterRef = ChapterRefResponse("half", 12, "4.5".toBigDecimal(), 6, "Half")))
    }

    private fun card(post: SocialPostResponse) = checkNotNull(ShownCard.of(post))

    private fun printed(words: CardText): ShownCard {
        val print = QuotePrintResponse(post.publishedAt, 1350, 7, "/print", null,
            CardRecipe(words = words).cardFields(), 1080)

        return card(post.copy(content = post.content?.copy(print = print)))
    }

    private fun excerpt(card: ShownCard) = (SendItem.card(post.id, card) as SendItem.Post).post.excerpt

    @Test
    fun aSharedPrintKeepsItsOwnCorrectionAndCutWithoutMovingThePassage() {
        val frozen = printed(CardText(CardRange(4, 8), "The tide withdrew."))
        val newer = printed(CardText(rewrite = "The waves returned."))

        assertEquals("The waves returned.", excerpt(newer))
        assertEquals("[…] tide […]", excerpt(frozen))
        assertEquals("The sea withdrew.", frozen.source.passage.original)
        assertEquals("The sea withdrew.", excerpt(card(post)))
    }

    @Test
    fun aCutMarksOnlyTheMissingPartsOfASentence() {
        assertEquals("The sea […]", excerpt(printed(CardText(CardRange(0, 7)))))
        assertEquals("Wait!", excerpt(printed(CardText(CardRange(5, 10), "Run. Wait! Go."))))
        assertEquals("Wait", excerpt(printed(CardText(CardRange(4, 8), "Run\nWait\nGo"))))
    }

    @Test
    fun sendingAPrintKeepsTheOriginalForNavigationAndUsesThePrintedWordsForSharing() {
        val card = printed(CardText(CardRange(0, 6), "Wait ! The tide is out."))
        val share = requireNotNull(SendItem.quote(card.source)?.picture)

        assertEquals("Wait\u202f!", share.excerpt)
        assertEquals("The sea withdrew.", share.passage.original)
        assertNull(share.copy(print = share.print?.copy(recipe = null)).excerpt)
    }

    @Test
    fun aCardOfAPostKnowsItsPlaceItsAuthorAndTheirQuote() {
        val card = card(post)

        assertEquals(CardOrigin.Post(8), card.origin)
        assertEquals(post.author.pseudo, card.author?.pseudo)
        assertEquals(4.5, card.source.passage.sourceNumber)
        assertFalse(card.shareable)
    }

    @Test
    fun thePostAndItsViewerAgreeOnTheImageAndTheChapterAtTheSource() {
        val print = QuotePrintResponse(post.publishedAt, 1920, 7, "/print", null,
            CardRecipe(ratio = CardRatio.STORY).cardFields(), 1080)
        val printed = post.copy(content = post.content?.copy(print = print))

        for (item in listOf(post, printed)) {
            val face = checkNotNull(item.asArticle().card)

            assertEquals(4.5, face.chapter)
            assertEquals(card(item).source.face, face)
        }

        assertEquals(1920, printed.asArticle().card?.image?.height)
        assertNull(post.copy(spoilerHidden = true, content = null).asArticle().card)
    }

    @Test
    fun oneSOwnCardNamesNoAuthorAndIsTheirsWhileItsQuoteIsThere() {
        val mine = post.copy(mine = true)

        assertNull(card(mine).author)
        assertTrue(card(mine).shareable)
        assertFalse(card(mine.copy(content = mine.content?.copy(quoteId = null))).shareable)
    }

    @Test
    fun aPostWithoutAPassageOrBehindAVeilHasNoCard() {
        assertNull(ShownCard.of(socialPost(9, text = "Words")))
        assertNull(ShownCard.of(post.copy(spoilerHidden = true, content = null)))
    }

    @Test
    fun aForwardedCardKeepsTheOriginalAuthorAndThePublishedPassage() {
        val author = DirectMemberResponse(avatarUrl = null, id = 3, pseudo = "Margaux")
        val share = checkNotNull(card(post).source.messageShare()).copy(quotePostId = post.id,
            quoteAuthor = author, quoteId = null)
        val draft = MessageDraft(kind = MessageKind.QUOTE, share = share)
        val message = PendingMessage.from(draft).bubble(chatId = 4, senderId = 2).copy(id = 7)

        val shown = checkNotNull(ShownCard.of(message, null))

        assertEquals(CardOrigin.Post(post.id), shown.origin)
        assertEquals("Margaux", shown.author?.pseudo)
        assertFalse(shown.shareable)
    }

    @Test
    fun aMessageShowsThePictureItCarriesAndNoneIsMadeUp() {
        val share = checkNotNull(card(post).source.messageShare())
        val draft = MessageDraft(kind = MessageKind.QUOTE, share = share)
        val message = PendingMessage.from(draft).bubble(chatId = 4, senderId = 2).copy(id = 7)
        val sender = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux")

        val card = checkNotNull(ShownCard.of(message, sender))

        assertEquals(CardOrigin.Message(4, 7), card.origin)
        assertEquals("Margaux", card.author?.pseudo)
        assertNull(card.source.print)
        assertNull(checkNotNull(ShownCard.of(message, null)).author)
    }
}
