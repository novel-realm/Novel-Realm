package com.novelrealm.mobile.feature.socialfeed.bubble

import com.novelrealm.client.model.ComposerContextResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.QuoteCardResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.carddesign.toDesign
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.data.quotecard.CardLook
import com.novelrealm.mobile.core.data.quotecard.CardTemplateId
import com.novelrealm.mobile.core.data.quotecard.QuoteCard
import org.junit.Assert.assertNotEquals
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.designsystem.text.UiText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class BubbleUiStateToolsTest : BubbleUiStateFixture() {
    @Test
    fun changingTheDesignOnAnotherDeviceChangesThePreviewButKeepsThePublicationRequest() {
        val saved = quote(7, 9, 3, "Ship at dawn")
        val design = QuoteCard(CardLook(CardTemplateId.VOILE), rewrite = "Ship at night")
        val changed = saved.copy(card = QuoteCardResponse(design.toDesign(), "saved.jpg", saved.createdAt))
        val state = BubbleUiState(PostDraft())
        val first = state.attaching(BubbleAction.PickCard(saved))
        val second = state.attaching(BubbleAction.PickCard(changed))

        assertEquals(first.request(), second.request())
        assertNotEquals(first.card, second.card)
        assertEquals(design, second.card?.source?.design)
        assertEquals("saved.jpg", second.card?.source?.photoUrl)
    }

    @Test
    fun theToolsDimWhereTheyCannotApply() {
        val withCard = BubbleUiState(PostDraft().withCard(attachment))
        val full = BubbleUiState(PostDraft().withImages(List(PostDraft.MAX_IMAGES) { image }))
        val one = BubbleUiState(PostDraft().withImages(listOf(image)))

        assertEquals(listOf(false, true, false), listOf(withCard.canAddImages, withCard.canAddCard, withCard.canAnchor))
        assertEquals(listOf(false, false, true), listOf(full.canAddImages, full.canAddCard, full.canAnchor))
        assertEquals(listOf(true, false, true), listOf(one.canAddImages, one.canAddCard, one.canAnchor))
    }

    @Test
    fun aGifCanHaveANovelButNoOtherMediaAndTravelsWithItsSizeAndPreview() {
        val gif = GifResponse(100, "dance", "preview", "url", 200)
        val state = BubbleUiState(PostDraft(gif = gif, text = "Caption").withBook(read))
        val request = state.draft.request(link)

        assertTrue(state.canAddGif && state.canAnchor)

        assertFalse(state.canAddCard || state.canAddImages)
        assertTrue(state.canPublish)
        assertTrue(PostDraft(gif = gif).canPublish)
        assertEquals(listOf("dance", "url", "preview", 200, 100, 30L), listOf(request.gifId, request.gifUrl,
            request.gifPreviewUrl, request.gifWidth, request.gifHeight, request.novelId))
        assertFalse(BubbleUiState(PostDraft(images = listOf(image))).canAddGif)
        assertFalse(BubbleUiState(PostDraft().withCard(attachment)).canAddGif)
        assertFalse(BubbleUiState(PostDraft(reviewId = 3)).canAddGif)
    }

    @Test
    fun aMentionOnlyStaysSelectedWhileTheWholeNameIsPresent() {
        val picked = PostDraft().written(BubbleAction.Write("Hi @Kaito", mapOf(9L to "Kaito")))
        val changed = picked.written(BubbleAction.Write("Hi @Kaitooo"))

        assertEquals(mapOf(9L to "Kaito"), picked.mentions)
        assertTrue(picked.canPublish)
        assertEquals(listOf(9L), picked.request().mentionedUserIds)
        assertNull(changed.request().mentionedUserIds)
        assertTrue(changed.mentions.isEmpty())
        assertTrue(changed.canPublish)
    }

    @Test
    fun anExternalCardCanBeChangedWithoutExposingTheWaitingPhotos() {
        val covered = PostDraft().withBook(novel).withImages(listOf(image)).withCard(attachment)
        val state = BubbleUiState(covered, active = true)

        assertTrue(state.canAddCard)
        assertFalse(state.canAddImages || state.canAddGif || state.canAnchor)
        assertEquals(BubbleStage.Writing, state.stage)
        assertEquals(novel.title, covered.staying()?.book?.title)
        assertNull(covered.leaving().book)
        assertTrue(covered.leaving().images.isEmpty())
    }

    @Test
    fun publishingWaitsForContentAndAsksForTermsOnSubmit() {
        val accepted = ComposerContextResponse(null, null, true, null, true)

        assertFalse(BubbleUiState(context = accepted).canPublish)
        assertTrue(BubbleUiState(PostDraft(text = "Bonjour"), accepted).canPublish)
        assertTrue(BubbleUiState(PostDraft(text = "Bonjour"), accepted.copy(termsAccepted = false)).canPublish)
        assertFalse(BubbleUiState(PostDraft(text = "a".repeat(PostDraft.MAX_TEXT + 1)), accepted).canPublish)
    }

    @Test
    fun theComposerSaysHowManyPicturesItLeftOutUnlessOneCouldNotBeRead() {
        val leftOut = UiText.Plural(R.plurals.feed_images_left_out_message, 3, listOf(4, 3))

        assertNull(imagesNotice(unread = 0, left = 0))
        assertEquals(leftOut, imagesNotice(unread = 0, left = 3))
        assertEquals(UiText.Resource(R.string.feed_image_read_failed_message), imagesNotice(unread = 1, left = 3))
    }
}
