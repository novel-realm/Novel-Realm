package com.novelrealm.mobile.feature.socialfeed.bubble

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.quote
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedChapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class BubbleViewModelTest : BubbleViewModelBaseTest() {
    @Test
    fun anEmptySpoilerSurvivesReopeningWithoutEnablingPublish() {
        val writer = model()
        writer.onAction(BubbleAction.Write("Word"))
        writer.onAction(BubbleAction.Resize(true))
        writer.onAction(BubbleAction.Write(""))
        writer.onAction(BubbleAction.ToggleSpoiler)

        val restored = model()
        assertTrue(restored.uiState.value.draft.spoiler)
        assertFalse(restored.uiState.value.canPublish)

        restored.onAction(BubbleAction.ToggleSpoiler)
        assertFalse(model().uiState.value.draft.spoiler)
    }

    @Test
    fun oneEditorMovesThroughAllStopsAndReopensOnTheSameDraft() {
        val model = model()
        val stages = mutableListOf(model.uiState.value.stage)

        for (action in listOf(BubbleAction.Write("Once"), BubbleAction.Resize(true), BubbleAction.Resize(false),
            BubbleAction.Close)) {
            model.onAction(action)
            stages += model.uiState.value.stage
        }

        model.onAction(BubbleAction.Settled)
        model.onAction(BubbleAction.Start(BubbleNavigation.Feed))

        assertEquals(listOf(BubbleStage.Bar, BubbleStage.Writing, BubbleStage.Full, BubbleStage.Writing,
            BubbleStage.Disc), stages)
        assertEquals("Once", model.uiState.value.draft.text)
        assertEquals(BubbleStage.Writing, model.uiState.value.stage)
    }

    @Test
    fun theDraftIsKeptAsItIsWrittenForTheAccountThatOpenedTheComposer() {
        val model = model()
        model.onAction(BubbleAction.Write("Mot à mot"))
        assertEquals("Mot à mot", kept()?.text)

        account = null
        model.onAction(BubbleAction.Write("Session finie"))
        account = 8L
        assertNull(kept())

        account = 7L
        assertEquals("Mot à mot", model().uiState.value.draft.text)
    }

    @Test
    fun aDraftFromThePreviousStorageMovesOnce() {
        earlier.saveQueue(listOf(PostDraft(text = "D'avant")), "7")

        val model = model()
        assertEquals("D'avant", model.uiState.value.draft.text)
        assertEquals(emptyList<PostDraft>(), earlier.loadQueue("7"))

        model.onAction(BubbleAction.Write(""))
        assertNull(kept())
    }

    @Test
    fun aCardRemovedDoesNotComeBackOnceAndroidRestoresTheComposer() {
        val passage = CardPassage("Le phare", 3, "Les Marées d'Ardent", null, 9, "Le phare")
        val model = model(BubbleNavigation.Card(DraftCard(4L, passage)))
        assertEquals(4L, model.uiState.value.draft.card?.quoteId)
        model.onAction(BubbleAction.RemoveCard)
        model.onAction(BubbleAction.Write("Sans carte"))

        val restored = model().uiState.value.draft
        assertEquals("Sans carte" to null, restored.text to restored.card)
    }

    @Test
    fun aReviewTakenOffGivesBackWhatWaitedBehindItAndDoesNotComeBack() {
        drafts().save(PostDraft(text = "Prologue", images = listOf(DraftImage("/tmp/a.jpg", 800, 600))))

        val model = model(sharedReview())
        model.onAction(BubbleAction.RemoveReview)

        val restored = model().uiState.value.draft
        assertEquals(listOf(null, null, 1), restored.run { listOf(reviewId, review, images.size) })
        assertEquals("Prologue", kept()?.text)
    }

    @Test
    fun anOutsideShareReopensSeparatelyUntilDismissedEvenAfterRemovingTheAttachment() {
        val original = PostDraft(text = "Prologue", spoiler = true)
        drafts().save(original)

        val share = model(sharedReview())
        share.onAction(BubbleAction.RemoveReview)
        share.onAction(BubbleAction.Write("Another caption"))

        val restored = model(checkNotNull(share.uiState.value.reopening).entry)

        assertEquals("Another caption", restored.uiState.value.draft.text)
        assertNull(restored.uiState.value.draft.reviewId)
        restored.onAction(BubbleAction.Close)

        assertEquals(original, model().uiState.value.draft)
    }

    @Test
    fun choosingACardInsideTheBubbleKeepsTheDraft() {
        val original = PostDraft(text = "Prologue", spoiler = true)
        drafts().save(original)

        model().onAction(BubbleAction.PickCard(quote(7, 9, 3, "Ship at dawn")))

        assertEquals(7L, kept()?.card?.quoteId)
        assertEquals(original, kept()?.copy(card = null))
    }

    @Test
    fun opensWithNothingLinkedThoughTheServerSuggestsTheChapterReadLast() {
        val model = model()

        assertTrue(model.uiState.value.ready)
        assertNull(model.uiState.value.draft.book)
        assertNull(model.uiState.value.bookCard)
    }

    @Test
    fun choosingANovelClosesTheDrawerAndLinksItWhole() {
        val model = model()

        model.onAction(BubbleAction.Open(BubbleSheet.Book))
        model.onAction(BubbleAction.PickBook(novel))

        assertNull(model.uiState.value.sheet)
        assertEquals(novel.novelId, model.uiState.value.draft.book?.localNovelId)
        assertNull(model.uiState.value.draft.book?.localChapterId)
        assertEquals(UiText.Resource(R.string.ui_chapter_whole_novel_label), model.uiState.value.bookCard?.selection)
    }

    @Test
    fun selectingAChapterLinksItsLocalIdAndClosesTheDrawer() {
        val model = model()
        val chapter = SelectedChapter(tides.chapter(9).id, "Chapter 9", 9.0)

        model.onAction(BubbleAction.PickBook(novel))
        model.onAction(BubbleAction.Open(BubbleSheet.Chapter))
        model.onAction(BubbleAction.PickChapter(chapter))

        assertNull(model.uiState.value.sheet)
        assertEquals(chapter.chapterId, model.uiState.value.draft.book?.localChapterId)
        assertEquals(UiText.Resource(R.string.common_chapter_number_short, listOf("9")),
            model.uiState.value.bookCard?.selection)
    }

    @Test
    fun changingBackToTheWholeNovelForgetsTheChapter() {
        val model = model()

        model.onAction(BubbleAction.PickBook(novel))
        model.onAction(BubbleAction.PickChapter(SelectedChapter(tides.chapter(9).id, "Chapter 9", 9.0)))
        model.onAction(BubbleAction.PickChapter(null))

        assertNull(model.uiState.value.draft.book?.localChapterId)
        assertNull(model.uiState.value.draft.book?.chapterTitle)
        assertEquals(UiText.Resource(R.string.ui_chapter_whole_novel_label), model.uiState.value.bookCard?.selection)
    }

    @Test
    fun theSpoilerToggleSendsTheFlagOnlyWhileSelected() {
        val model = model()
        model.onAction(BubbleAction.Write("Le phare était la clé"))

        model.onAction(BubbleAction.ToggleSpoiler)

        val declared = model.uiState.value
        model.onAction(BubbleAction.ToggleSpoiler)

        assertEquals(true, declared.draft.request().spoiler)
        assertNull(model.uiState.value.draft.request().spoiler)
    }
}
