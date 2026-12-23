package com.novelrealm.mobile.feature.socialfeed.composer

import com.novelrealm.client.model.ComposerContextResponse
import com.novelrealm.client.model.SuggestedChapter
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.communitypick.PickChapter
import com.novelrealm.mobile.core.data.communitypick.PickNovel
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.socialfeed.composertools.AudienceLine
import com.novelrealm.mobile.feature.socialfeed.composertools.foundLine
import com.novelrealm.mobile.feature.socialfeed.composertools.openingIndex
import com.novelrealm.mobile.feature.socialfeed.composertools.readLabel
import com.novelrealm.mobile.feature.socialfeed.composertools.recentLine
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ComposerUiStateTest {
    private val passage = CardPassage("La mer montait.", 3, "Les Marées d'Ardent", null, 12, "La digue")
    private val novel = PickNovel(3, "Les Marées d'Ardent", null, "Auteur", true, 30, PickChapter(40, "", 12.0))
    private val image = DraftImage("/tmp/a.jpg", 800, 600)
    private val read = novel.copy(cover = "/c.jpg", lastRead = PickChapter(90, "Le phare", 9.0),
        readAt = kotlin.time.Instant.parse("2026-12-06T10:00:00Z"))
    private val chapter = PickChapter(140, "La tempête", 14.0)
    private val link = LinkedBook(serverNovelId = 30, serverEditionId = 33, serverChapterId = 400)

    @Test
    fun aCardReplacesTheImagesAndHoldsTheBookToItsChapter() {
        val draft = PostDraft(text = "Quelle scène").withImages(listOf(image)).withCard(9, passage)

        assertEquals(emptyList<DraftImage>(), draft.images)
        assertEquals(12.0, draft.book?.chapterNumber)
        assertEquals(draft, draft.withBook(novel))
        assertEquals(draft, draft.withChapter(null))
        assertNull(ComposerUiState(draft).bookCard)
        assertEquals(14.0, draft.withoutCard().withBook(novel).withChapter(chapter).book?.chapterNumber)
    }

    @Test
    fun aCardTakesThePlaceOfAReviewAndABookHiddenBehindAReviewVeilsNobody() {
        val review = DraftReview(serverNovelId = 30, rating = 4)
        val draft = PostDraft(text = "Quelle fin").withBook(read).withReview(9, review)

        assertNull(ComposerUiState(draft).bookCard)
        assertNull(ComposerUiState(draft).audience)
        assertEquals(read.title, ComposerUiState(draft.withoutReview()).bookCard?.title)
        assertNull(draft.withCard(9, passage).request().reviewId)
    }

    @Test
    fun removingAnAlreadyPublishedQuoteCannotPromiseProtectionFromAnUnlinkedChapter() {
        val recovered = PostDraft(text = "Spoiler").withCard(9, passage).keepUnsentEdits()
        val edited = recovered.withoutCard()

        assertNull(edited.book)
        assertNull(ComposerUiState(edited).audience)
        assertNull(edited.request().chapterId)
        assertNull(recovered.withImages(listOf(image)).book)
        assertTrue(recovered.copy(spoiler = true).withoutCard().spoiler)
    }

    @Test
    fun theCardOfTheNovelNamesItsChapterOrTheWholeNovel() {
        val recent = PostDraft().withBook(read)
        val card = ComposerUiState(recent).bookCard

        assertEquals("Les Marées d'Ardent", card?.title)
        assertEquals(
            UiText.Resource(R.string.ui_chapter_title_label,
                listOf(UiText.Resource(R.string.common_chapter_number_short, listOf("9")), "Le phare")), card?.line)
        assertEquals(
            UiText.Resource(R.string.ui_chapter_title_label,
                listOf(UiText.Resource(R.string.common_chapter_number_short, listOf("14")), "La tempête")),
                    ComposerUiState(recent.withChapter(chapter)).bookCard?.line)
        assertEquals(UiText.Resource(R.string.ui_chapter_whole_novel_label),
            ComposerUiState(recent.withChapter(null)).bookCard?.line)
        assertEquals(UiText.Resource(R.string.common_chapter_number_short, listOf("12")),
            ComposerUiState(PostDraft().withBook(novel)).bookCard?.line)
        assertTrue(PostDraft().withBook(novel.copy(lastRead = null)).book!!.wholeNovel)
    }

    @Test
    fun theRequestSendsTheChapterOnlyWhileItVeilsAndNeverABookWithACard() {
        val anchored = PostDraft(text = "  Enfin  ").withBook(novel).request(link)
        val whole = PostDraft(text = "Fini").withBook(novel).withChapter(null).request(link)
        val card = PostDraft().withCard(9, passage).request(link)
        val uploaded = PostDraft().withImages(listOf(image, image.copy(path = "/tmp/b.jpg", mediaId = 31))).request()

        assertEquals(listOf("Enfin", 30L, 400L), listOf(anchored.text, anchored.novelId, anchored.chapterId))
        assertEquals(listOf(30L, null), listOf(whole.novelId, whole.chapterId))
        assertEquals(listOf(9L, null, null), listOf(card.quoteId, card.novelId, card.text))
        assertEquals(listOf(31L), uploaded.media?.map { it.id })
    }

    @Test
    fun nothingIsLinkedUntilTheMemberPicksANovelAndOnlyADeclaredSpoilerSendsTheFlag() {
        val suggested = SuggestedChapter(40, 12, null, null, 3, null, "Les Marées d'Ardent")
        val state = ComposerUiState(context = ComposerContextResponse(suggested, null, true, null, true))
        val declared = PostDraft(text = "Le phare !", spoiler = true)

        assertNull(state.draft.book)
        assertNull(state.bookCard)
        assertNull(state.audience)
        assertEquals(true, declared.request().spoiler)
        assertNull(PostDraft(text = "Le phare !").request().spoiler)
    }

    @Test
    fun theToolsDimWhereTheyCannotApply() {
        val withCard = ComposerUiState(PostDraft().withCard(9, passage))
        val full = ComposerUiState(PostDraft().withImages(List(PostDraft.MAX_IMAGES) { image }))
        val one = ComposerUiState(PostDraft().withImages(listOf(image)))

        assertEquals(listOf(false, true, false), listOf(withCard.canAddImages, withCard.canAddCard, withCard.canAnchor))
        assertEquals(listOf(false, false, true), listOf(full.canAddImages, full.canAddCard, full.canAnchor))
        assertEquals(listOf(true, false, true), listOf(one.canAddImages, one.canAddCard, one.canAnchor))
    }

    @Test
    fun publishingWaitsForContentAndAsksForTermsOnSubmit() {
        val accepted = ComposerContextResponse(null, null, true, null, true)

        assertFalse(ComposerUiState(context = accepted).canPublish)
        assertTrue(ComposerUiState(PostDraft(text = "Bonjour"), accepted).canPublish)
        assertTrue(ComposerUiState(PostDraft(text = "Bonjour"), accepted.copy(termsAccepted = false)).canPublish)
        assertFalse(ComposerUiState(PostDraft(text = "a".repeat(PostDraft.MAX_TEXT + 1)), accepted).canPublish)
    }

    @Test
    fun oneLineSaysWhoWillSeeThePost() {
        val chapterLinked = PostDraft().withBook(read)

        assertEquals(AudienceLine(UiText.Resource(R.string.feed_spoiler_chapter_audience, listOf("9"))),
            ComposerUiState(chapterLinked).audience)
        assertEquals(AudienceLine(UiText.Resource(R.string.feed_spoiler_chapter_audience, listOf("12"))),
            ComposerUiState(PostDraft().withCard(9, passage)).audience)
        assertEquals(AudienceLine(UiText.Resource(R.string.feed_spoiler_audience), declared = true),
            ComposerUiState(chapterLinked.copy(spoiler = true)).audience)
        assertNull(ComposerUiState(chapterLinked.withChapter(null)).audience)
        assertNull(ComposerUiState(PostDraft(text = "Hm")).audience)
    }

    @Test
    fun aChapterWithoutANumberIsNamedByItsTitleAndStillVeilsThePost() {
        val prologue = PickChapter(80, "Prologue", number = null)
        val linked = ComposerUiState(PostDraft().withBook(novel.copy(lastRead = prologue)))
        val picked = ComposerUiState(PostDraft().withBook(read).withChapter(prologue))
        val yesterday = UiText.Resource(R.string.ui_read_yesterday_label)

        assertEquals(UiText.Raw("Prologue"), linked.bookCard?.line)
        assertEquals(linked.bookCard?.line, picked.bookCard?.line)
        assertEquals(AudienceLine(UiText.Resource(R.string.feed_spoiler_unnumbered_chapter_audience)), linked.audience)
        assertEquals(linked.audience, picked.audience)
        assertEquals(400L, linked.draft.copy(text = "Hm").request(link).chapterId)
        assertEquals(UiText.Resource(R.string.feed_book_chapter_title, listOf(UiText.Raw("Prologue"), yesterday)),
            recentLine(novel.copy(lastRead = prologue), yesterday))
        assertEquals(UiText.Raw("Prologue"), foundLine(novel.copy(author = null, lastRead = prologue)))
    }

    @Test
    fun aChapterBetweenTwoNumbersKeepsItsDecimals() {
        val interlude = PickChapter(80, "Chapitre 12.1 - La digue", number = 12.100000381469727)
        val state = ComposerUiState(PostDraft().withBook(novel.copy(lastRead = interlude)))

        assertEquals(UiText.Raw("Chapitre 12.1 - La digue"), state.bookCard?.line)
        assertEquals(AudienceLine(UiText.Resource(R.string.feed_spoiler_chapter_audience, listOf("12.1"))),
            state.audience)
    }

    @Test
    fun theSheetListsTheNovelsReadLastUntilTheMemberSearches() {
        val other = read.copy(novelId = 5, title = "Shadow Slave", lastRead = PickChapter(30, "", 3.0))
        val listed = ComposerUiState(recent = listOf(read, other), novels = listOf(novel))

        assertNull(listed.linkable)
        assertEquals(listOf(novel), listed.copy(query = "mar").linkable)
        assertEquals(listOf(novel), listed.copy(recent = emptyList()).linkable)
        assertEquals(UiText.Resource(R.string.feed_book_chapter_title,
            listOf(UiText.Resource(R.string.common_chapter_number_short, listOf("12")), "Auteur")), foundLine(novel))
        assertNull(foundLine(novel.copy(author = null, lastRead = null)))
    }

    @Test
    fun aReadSaysWhenAndTheChapterListOpensOnTheChapterNamed() {
        val clock = Clock.fixed(Instant.parse("2026-12-06T12:00:00Z"), ZoneOffset.UTC)
        val chapters = List(10) { chapter.copy(chapterId = it.toLong(), number = it + 1.0) }

        val dateFormat = DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)

        assertEquals(
            UiText.Resource(R.string.ui_read_relative_label,
                listOf(UiText.Plural(R.plurals.ui_date_relative_hour_count, 2))),
                    readLabel("2026-12-06T10:00:00Z", dateFormat, clock))
        assertEquals(UiText.Resource(R.string.ui_read_yesterday_label),
            readLabel("2026-12-05T08:00:00Z", dateFormat, clock))
        assertEquals(UiText.Resource(R.string.ui_read_date_label, listOf("2 déc.")),
            readLabel("2026-12-02T08:00:00Z", dateFormat, clock))
        assertEquals(6, openingIndex(chapters, current = 7))
        assertEquals(0, openingIndex(chapters, current = null))
    }

    @Test
    fun aBookOfThePhoneKeepsItsOwnIdsAndAQuoteTheServers() {
        val anchored = PostDraft().withBook(novel).withChapter(chapter).book
        val quoted = PostDraft().withCard(9, passage).book

        assertEquals(listOf(3L, 140L, 30L), listOf(anchored?.localNovelId, anchored?.localChapterId,
            anchored?.serverNovelId))
        assertEquals(listOf(0L, null, 3L), listOf(quoted?.localNovelId, quoted?.localChapterId, quoted?.serverNovelId))
        assertNull(PostDraft(text = "Sans lien").withBook(novel).request().novelId)
    }

    @Test
    fun theComposerSaysHowManyPicturesItLeftOutUnlessOneCouldNotBeRead() {
        val leftOut = UiText.Plural(R.plurals.feed_images_left_out_message, 3, listOf(4, 3))

        assertNull(imagesNotice(unread = 0, left = 0))
        assertEquals(leftOut, imagesNotice(unread = 0, left = 3))
        assertEquals(UiText.Resource(R.string.feed_image_read_failed_message), imagesNotice(unread = 1, left = 3))
    }
}
