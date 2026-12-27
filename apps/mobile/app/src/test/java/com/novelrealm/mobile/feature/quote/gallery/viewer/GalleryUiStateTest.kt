package com.novelrealm.mobile.feature.quote.gallery.viewer

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.mobile.core.data.carddesign.toDesign
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.publication.gifPost
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.CardPicture
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import com.novelrealm.mobile.core.data.quotecard.CardTemplateId
import com.novelrealm.mobile.core.data.quotecard.PictureSource
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand.EDIT
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand.NOVEL
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand.POST
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand.SAVE
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand.SEND
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand.SHARE
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryUiStateTest {
    private val passage = CardPassage("Le monde se tait.", 3, "Shadow Slave", null, 9, "Wishful Thinking")
    private val card = GalleryItem.Card(passage, quoteId = 5, postId = 8, signature = "Iris")
    private val image = GalleryItem.Image("/uploads/a.jpg", null, "Iris", "2026-12-06T10:00:00Z",
        bookLabel = "Shadow Slave", chapterNumber = 12.0)

    @Test
    fun theSendSheetKeepsTheGalleryCardsDesignPhotoAndChapterNumber() {
        val post = socialPost(8, kind = SocialPostKind.QUOTE, text = "Caption")
        val ref = ChapterRefResponse("half", 12, "4.5".toBigDecimal(), 6, "Half")
        val design = QuoteCard(CardLook(CardTemplateId.VOILE), ratio = CardRatio.SQUARE, rewrite = "At sea",
            picture = CardPicture(PictureSource.PHOTO))
        val saved = QuoteCardResponse(design.toDesign(), "sea.jpg", post.updatedAt)
        val content = post.content?.copy(quotedText = passage.original, quoteId = 5, card = saved)
        val published = post.copy(content = content,
            book = PostBookResponse(author = null, chapterId = 12, chapterNumber = 6, chapterTitle = ref.title,
                coverImageUrl = null, novelId = 3, title = passage.novel, chapterRef = ref, novelRef = null))

        val route = requireNotNull(GalleryRoute.post(published, 0))
        val opened = bookRefJson.decodeFromString(ITEMS, route.items).single() as GalleryItem.Card
        val share = requireNotNull(opened.source().messageShare())

        assertEquals(4.5, opened.passage.sourceNumber)
        assertEquals(ref, share.chapterRef)
        assertEquals(saved, share.card)
    }

    @Test
    fun aGifPreviewIsNotAPhotoInTheGallery() {
        assertNull(GalleryRoute.post(gifPost(), 0))
    }

    @Test
    fun leavingKeepsTheQuoteInTheGalleryWithoutTheReadersSignature() {
        val post = socialPost(8, kind = SocialPostKind.QUOTE, text = "Caption")
        val published = post.copy(
            content = post.content?.copy(quotedText = passage.original, quoteId = 5),
            book = PostBookResponse(author = null, chapterId = 12, chapterNumber = passage.chapter,
                chapterTitle = passage.chapterTitle, coverImageUrl = passage.cover, novelId = passage.novelId,
                title = passage.novel, chapterRef = null, novelRef = null),
        )

        val anonymous = published.copy(author = post.author.copy(deleted = true))

        val original = postItems(published).single() as GalleryItem.Card
        val kept = postItems(anonymous).single() as GalleryItem.Card

        assertEquals(passage, kept.passage)
        assertEquals(post.author.pseudo, original.signature)
        assertNull(kept.signature)
        assertEquals(original.copy(signature = null), kept)
    }

    @Test
    fun theAuthorOfACardChangesItAndAVisitorDoesNot() {
        assertEquals(listOf(SHARE, SEND, SAVE, NOVEL, EDIT), commands(card, mine = true, GalleryOrigin.POST))
        assertEquals(listOf(SHARE, SAVE, NOVEL), commands(card, mine = false, GalleryOrigin.POST))
        assertEquals(listOf(SHARE, SAVE, NOVEL), commands(card.copy(quoteId = null), mine = true, GalleryOrigin.POST))
    }

    @Test
    fun onlyACardOfAProfileLeadsToItsPost() {
        assertEquals(listOf(SHARE, SAVE, NOVEL, POST), commands(card, mine = false, GalleryOrigin.PROFILE))
        assertEquals(listOf(SHARE, SAVE, NOVEL), commands(card.copy(postId = null), false, GalleryOrigin.PROFILE))
    }

    @Test
    fun anImageLeadsToItsNovelOnlyWhenItsPostHasABook() {
        assertEquals(listOf(SHARE, SAVE), commands(image, mine = true, GalleryOrigin.POST))
        assertEquals(listOf(SHARE, SAVE, NOVEL), commands(image.copy(novelId = 3), false, GalleryOrigin.POST))
        assertEquals(emptyList<Any>(), commands(null, mine = true, GalleryOrigin.POST))
    }

    @Test
    fun theRouteKeepsItsItemsAndAnIndexWithinThem() {
        val route = GalleryRoute.of(listOf(card, image), 7, null, GalleryOrigin.POST)

        assertEquals(listOf(card, image), Json.decodeFromString(ITEMS, route.items))
        assertEquals(1, route.index)
    }

    @Test
    fun theItemShownPrintsFirstThenTheNextThenThePrevious() {
        assertEquals(listOf(4, 5, 3), neighbours(4, 10))
    }

    @Test
    fun theEndsOfTheViewerKeepOnlyTheirOneNeighbour() {
        assertEquals(listOf(0, 1), neighbours(0, 10))
        assertEquals(listOf(9, 8), neighbours(9, 10))
        assertEquals(listOf(0), neighbours(0, 1))
    }

    @Test
    fun aCardKeepsTheAspectOfItsRatioAndThePortraitOneUntilItIsRead() {
        val state = GalleryUiState(listOf(card, image, card), 0, mine = true, GalleryOrigin.POST,
            ratios = listOf(CardRatio.STORY, null, CardRatio.SQUARE))

        assertEquals(9f / 16f, state.aspect(0), 0f)
        assertEquals(4f / 5f, state.aspect(1), 0f)
        assertEquals(1f, state.aspect(2), 0f)
        assertEquals(4f / 5f, state.aspect(3), 0f)
    }
}
