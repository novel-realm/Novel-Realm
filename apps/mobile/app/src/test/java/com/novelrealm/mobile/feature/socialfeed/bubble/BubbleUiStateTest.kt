package com.novelrealm.mobile.feature.socialfeed.bubble

import com.novelrealm.client.model.ComposerContextResponse
import com.novelrealm.client.model.SuggestedChapter
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal open class BubbleUiStateFixture {
    protected val passage = CardPassage("La mer montait.", 3, "Les Marées d'Ardent", null, 12, "La digue")
    protected val attachment = DraftCard(9, passage)
    protected val novel = SelectedNovel(3, "Les Marées d'Ardent", null, 30, "Auteur")
    protected val image = DraftImage("/tmp/a.jpg", 800, 600)
    protected val read = novel.copy(cover = "/c.jpg")
    protected val lighthouse = SelectedChapter(90, "Le phare", 9.0)
    protected val chapter = SelectedChapter(140, "La tempête", 14.0)
    protected val link = LinkedBook(serverNovelId = 30, serverEditionId = 33, serverChapterId = 400)
}

internal class BubbleUiStateTest : BubbleUiStateFixture() {
    @Test
    fun choosingARecentNovelNeverAttachesItsLastChapter() {
        val draft = PostDraft(text = "A novel").withBook(read)

        assertTrue(draft.book!!.wholeNovel)
        assertNull(draft.book.localChapterId)
        assertNull(draft.request(link).chapterId)
    }

    @Test
    fun aCardCoversPhotosAndKeepsItsOwnChapter() {
        val draft = PostDraft(text = "Quelle scène").withImages(listOf(image)).withCard(attachment)

        assertEquals(listOf(image), draft.withoutCard().images)
        assertTrue(draft.leaving().images.isEmpty())
        assertEquals(12, draft.card?.passage?.chapter)
        assertEquals(draft, draft.withBook(novel))
        assertEquals(draft, draft.withChapter(null))
        assertNull(BubbleUiState(draft).bookCard)
        assertEquals(14.0, draft.withoutCard().withBook(novel).withChapter(chapter).book?.chapterNumber)
    }

    @Test
    fun aCardTakesThePlaceOfAReviewAndABookHiddenBehindAReviewVeilsNobody() {
        val review = DraftReview(serverNovelId = 30, rating = 4)
        val draft = PostDraft(text = "Quelle fin").withBook(read).withReview(9, review)

        assertNull(BubbleUiState(draft).bookCard)
        assertEquals(read.title, BubbleUiState(draft.withoutReview()).bookCard?.title)
        assertNull(draft.withCard(attachment).request().reviewId)
    }

    @Test
    fun removingAnAlreadyPublishedQuoteCannotPromiseProtectionFromAnUnlinkedChapter() {
        val recovered = PostDraft(text = "Spoiler").withCard(attachment).keepUnsentEdits()
        val edited = recovered.withoutCard()

        assertNull(edited.book)
        assertNull(edited.request().chapterId)
        assertTrue(recovered.copy(spoiler = true).withoutCard().spoiler)
    }

    @Test
    fun theCardOfTheNovelNamesItsChapterOrTheWholeNovel() {
        val recent = PostDraft().withBook(read).withChapter(lighthouse)
        val card = BubbleUiState(recent).bookCard

        assertEquals("Les Marées d'Ardent", card?.title)
        assertEquals("Auteur", card?.author)
        assertEquals(
            UiText.Resource(R.string.ui_attachment_chapter_label,
                listOf(UiText.Resource(R.string.common_chapter_number_short, listOf("9")), "Le phare")),
            card?.selection)
        assertEquals(
            UiText.Resource(R.string.ui_attachment_chapter_label,
                listOf(UiText.Resource(R.string.common_chapter_number_short, listOf("14")), "La tempête")),
            BubbleUiState(recent.withChapter(chapter)).bookCard?.selection)
        assertEquals(UiText.Resource(R.string.ui_chapter_whole_novel_label),
            BubbleUiState(recent.withChapter(null)).bookCard?.selection)
        assertEquals(UiText.Resource(R.string.common_chapter_number_short, listOf("12")),
            BubbleUiState(PostDraft().withBook(novel).withChapter(SelectedChapter(40, "", 12.0))).bookCard?.selection)
        assertTrue(PostDraft().withBook(novel).book!!.wholeNovel)
    }

    @Test
    fun theRequestSendsTheChapterOnlyWhileItVeilsAndNeverABookWithACard() {
        val anchored = PostDraft(text = "  Enfin  ").withBook(novel).withChapter(chapter).request(link)
        val whole = PostDraft(text = "Fini").withBook(novel).withChapter(null).request(link)
        val card = PostDraft().withCard(attachment).request(link)
        val uploaded = PostDraft().withImages(listOf(image, image.copy(path = "/tmp/b.jpg", mediaId = 31))).request()

        assertEquals(listOf("Enfin", 30L, 400L), listOf(anchored.text, anchored.novelId, anchored.chapterId))
        assertEquals(listOf(30L, null), listOf(whole.novelId, whole.chapterId))
        assertEquals(listOf(9L, null, null), listOf(card.quoteId, card.novelId, card.text))
        assertEquals(listOf(31L), uploaded.media?.map { it.id })
    }

    @Test
    fun nothingIsLinkedUntilTheMemberPicksANovelAndOnlyADeclaredSpoilerSendsTheFlag() {
        val suggested = SuggestedChapter(40, 12, null, null, 3, null, "Les Marées d'Ardent")
        val state = BubbleUiState(context = ComposerContextResponse(suggested, null, true, null, true))
        val declared = PostDraft(text = "Le phare !", spoiler = true)

        assertNull(state.draft.book)
        assertNull(state.bookCard)
        assertEquals(true, declared.request().spoiler)
        assertNull(PostDraft(text = "Le phare !").request().spoiler)
    }

    @Test
    fun aChapterWithoutANumberIsNamedByItsTitleAndStillVeilsThePost() {
        val prologue = SelectedChapter(80, "Prologue", number = null)
        val linked = BubbleUiState(PostDraft().withBook(read).withChapter(prologue))

        assertEquals(UiText.Raw("Prologue"), linked.bookCard?.selection)
        assertEquals(400L, linked.draft.copy(text = "Hm").request(link).chapterId)
    }

    @Test
    fun aChapterBetweenTwoNumbersKeepsItsDecimals() {
        val interlude = SelectedChapter(80, "Chapitre 12.1 - La digue", number = 12.100000381469727)
        val state = BubbleUiState(PostDraft().withBook(novel).withChapter(interlude))

        assertEquals(UiText.Resource(R.string.ui_attachment_chapter_label,
            listOf(UiText.Resource(R.string.common_chapter_number_short,
                listOf(UiText.Resource(R.string.ui_chapter_decimal_label, listOf("12", "1")))), "La digue")),
            state.bookCard?.selection)
    }

    @Test
    fun aBookOfThePhoneKeepsItsOwnIdsAndAQuoteTheServers() {
        val anchored = PostDraft().withBook(novel).withChapter(chapter).book
        val quoted = PostDraft().withCard(attachment).card

        assertEquals(listOf(3L, 140L, 30L), listOf(anchored?.localNovelId, anchored?.localChapterId,
            anchored?.serverNovelId))
        assertEquals(3L, quoted?.passage?.novelId)
        assertNull(PostDraft(text = "Sans lien").withBook(novel).request().novelId)
    }
}
