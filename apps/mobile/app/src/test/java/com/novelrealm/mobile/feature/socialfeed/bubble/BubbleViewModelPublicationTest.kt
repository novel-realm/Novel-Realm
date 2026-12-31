package com.novelrealm.mobile.feature.socialfeed.bubble

import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

internal class BubbleViewModelPublicationTest : BubbleViewModelBaseTest() {
    @Test
    fun aGifAndMentionSurviveClosingAndRetryFromTheOutbox() {
        val gif = GifResponse(100, "dance", "preview", "url", 200)
        val model = model()

        model.onAction(BubbleAction.PickGif(gif))
        model.onAction(BubbleAction.Write("Hi @Kaito", mapOf(9L to "Kaito")))
        model.onAction(BubbleAction.Close)

        offline = true
        model().onAction(BubbleAction.Publish)

        val waiting = outbox.posts.value.single()
        val restored = model(BubbleNavigation.Outbox(waiting.key))
        offline = false
        restored.onAction(BubbleAction.Publish)

        assertTrue(waiting.canRetry)
        assertEquals(gif, waiting.draft.gif)
        assertEquals(mapOf(9L to "Kaito"), waiting.draft.mentions)
        assertEquals(listOf(9L), requests.last().mentionedUserIds)
        assertEquals("url", requests.last().gifUrl)
        assertEquals(requests.first(), requests.last())
        assertTrue(outbox.posts.value.isEmpty())
    }

    @Test
    fun aPostPublishedWhileAnotherIsOnItsWayWaitsItsTurnAndBothReachTheServer() {
        gate = CompletableDeferred()

        val first = model()
        first.onAction(BubbleAction.Write("Premier"))
        first.onAction(BubbleAction.Publish)

        val second = model()
        second.onAction(BubbleAction.Write("Second"))
        second.onAction(BubbleAction.Publish)

        val closed = second.uiState.value.published
        gate?.complete(Unit)

        assertTrue(closed)
        assertEquals(listOf("Premier", "Second"), received)
        assertNull(kept())
    }

    @Test
    fun publishingWritesTheQueueOffTheMainThreadThenCloses() {
        val held = StandardTestDispatcher()

        io = held

        val model = model()
        model.onAction(BubbleAction.Write("Ailleurs"))
        model.onAction(BubbleAction.Publish)

        model.onAction(BubbleAction.Publish)

        val beforeTheWrite = outbox.posts.value.size to model.uiState.value.published
        held.scheduler.advanceUntilIdle()

        assertEquals((0 to false) to true, beforeTheWrite to model.uiState.value.published)
        assertEquals(listOf("Ailleurs"), received)
    }

    @Test
    fun aQueueWriteFailureLeavesTheDraftOpenForAnotherAttempt() {
        val blocked = folder.newFolder("outbox-${account.toString().hashCode()}.json.tmp")
        val model = model()
        model.onAction(BubbleAction.Write("Only copy"))
        model.onAction(BubbleAction.Publish)

        assertEquals("Only copy", kept()?.text)
        assertTrue(model.uiState.value.active)
        assertFalse(model.uiState.value.publishing)
        assertEquals(UiText.Resource(R.string.feed_queue_failed_message), model.uiState.value.message)
        assertTrue(outbox.posts.value.isEmpty())
        assertTrue(received.isEmpty())

        assertTrue(blocked.delete())
        model.onAction(BubbleAction.Publish)

        assertNull(kept())
        assertEquals(listOf("Only copy"), received)
    }

    @Test
    fun theQueueRejectsAPostWhenTheAccountChangesDuringTheWrite() {
        val held = StandardTestDispatcher()

        io = held

        val model = model()
        model.onAction(BubbleAction.Write("Mine"))
        model.onAction(BubbleAction.Publish)
        account = 8L
        held.scheduler.advanceUntilIdle()

        assertFalse(model.uiState.value.published)
        assertTrue(received.isEmpty())
        assertNull(kept())

        account = 7L
        assertEquals("Mine", kept()?.text)
    }

    @Test
    fun aFailedPostGoneFromTheQueueDoesNotOpenOrReplaceTheWaitingDraft() {
        drafts().save(PostDraft(text = "Waiting"))

        val model = model(BubbleNavigation.Outbox("gone"))

        assertFalse(model.uiState.value.active)
        assertEquals("Waiting", kept()?.text)
    }

    @Test
    fun aTapOnAFailedPostOpensItAndLeavingKeepsItInItsRowBesideTheKeptDraft() {
        offline = true

        val failed = PostDraft(text = "Échoué")
        outbox.send(failed)
        drafts().save(PostDraft(text = "Brouillon"))

        val model = model(BubbleNavigation.Outbox(failed.key))
        val opened = model.uiState.value.draft
        model.onAction(BubbleAction.Write(""))
        model.onAction(BubbleAction.Write("Échoué, corrigé"))

        assertEquals(failed, opened)
        assertEquals(listOf(failed.copy(text = "Échoué, corrigé")), outbox.posts.value.map { it.draft })
        assertEquals("Brouillon", kept()?.text)
    }

    @Test
    fun aCardFromTheForgeLeavesWaitingPhotosOnDiskAndOutOfThePublishedPost() {
        val picture = DraftImage(folder.newFile("kept.jpg").path, 800, 600, "A lighthouse")
        val passage = CardPassage("The night", 3, "Dracula", null, 2, "Arrival")
        val waiting = PostDraft(text = "First night @Kaito", images = listOf(picture), spoiler = true,
            mentions = mapOf(9L to "Kaito"))
        drafts().save(waiting)

        val model = model(BubbleNavigation.Card(DraftCard(4L, passage)))
        model.onAction(BubbleAction.Publish)

        assertEquals(CreateSocialPostRequest(quoteId = 4), requests.single())
        assertEquals(waiting, kept())
        assertTrue(File(picture.path).exists())
    }

    @Test
    fun theWordsLeftOnACardComeBackWithTheSameCardAndNeverWithAnother() {
        val waiting = PostDraft(text = "First night")
        val dawn = DraftCard(4L, CardPassage("The night", 3, "Dracula", null, 2, "Arrival"))
        val dusk = dawn.copy(quoteId = 5L)
        drafts().save(waiting)

        val model = model(BubbleNavigation.Card(dawn))
        model.onAction(BubbleAction.Write("This line"))
        model.onAction(BubbleAction.Close)

        val other = model(BubbleNavigation.Card(dusk))
        assertEquals("", other.uiState.value.draft.text)
        assertEquals(5L, other.uiState.value.draft.card?.quoteId)
        assertEquals(waiting, kept())
    }

    @Test
    fun closingACardWithWordsOnItThenSharingItAgainContinuesThem() {
        val waiting = PostDraft(text = "First night")
        val card = DraftCard(4L, CardPassage("The night", 3, "Dracula", null, 2, "Arrival"))
        drafts().save(waiting)

        val model = model(BubbleNavigation.Card(card))
        model.onAction(BubbleAction.Write("This line"))
        model.onAction(BubbleAction.Close)

        val again = model(BubbleNavigation.Card(card))
        assertEquals("This line", again.uiState.value.draft.text)
        assertEquals(card, again.uiState.value.draft.card)
        again.onAction(BubbleAction.Publish)

        assertEquals("This line", requests.single().text)
        assertEquals(waiting, kept())
        assertEquals("", model(BubbleNavigation.Card(card)).uiState.value.draft.text)
    }

    @Test
    fun aReviewLeavesTheDraftWithItsWordsAndItsMark() {
        val picture = DraftImage(folder.newFile("waiting.jpg").path, 800, 600)
        val waiting = PostDraft(text = "Read it in one night", images = listOf(picture), spoiler = true)
        drafts().save(waiting)

        val model = model(sharedReview())
        val opened = model.uiState.value
        model.onAction(BubbleAction.Write("Review caption"))
        model.onAction(BubbleAction.Publish)

        val sent = requests.single()
        assertEquals("Les Marées d'Ardent" to "A slow start", opened.draft.review?.run { title to body })
        assertFalse(opened.canAddImages || opened.canAddCard || opened.canAnchor)
        assertEquals(CreateSocialPostRequest(reviewId = 9, text = "Review caption"), sent)
        assertEquals(waiting, kept())
        assertTrue(File(picture.path).exists())
    }

    @Test
    fun aFailedShareKeepsItsOwnCaptionInTheOutboxAndTheFirstDraftInTheBubble() {
        val waiting = PostDraft(text = "Original", spoiler = true)
        drafts().save(waiting)
        offline = true

        val model = model(sharedReview())
        model.onAction(BubbleAction.Write("New"))
        model.onAction(BubbleAction.Publish)

        val failed = outbox.posts.value.single().draft
        assertEquals("New", failed.text)
        assertFalse(failed.spoiler)
        assertEquals(waiting, model().uiState.value.draft)
    }

    @Test
    fun aReviewSharedWithoutANetworkWaitsInTheOutboxAndNothingStaysInTheComposer() {
        offline = true

        val model = model(sharedReview())
        model.onAction(BubbleAction.Write("Read it in one night"))
        model.onAction(BubbleAction.Publish)

        val failed = outbox.posts.value.single().draft
        val edited = model(BubbleNavigation.Outbox(failed.key)).uiState.value.draft
        assertEquals(9L to "Read it in one night", failed.reviewId to failed.text)
        assertEquals("A slow start", edited.review?.body)
        assertNull(kept())
    }

    @Test
    fun aPostKeptBackByTheRulesOfTheCommunityStaysInTheComposerWhichSaysWhatItNeeds() {
        accepted = false

        val model = model()
        model.onAction(BubbleAction.Write("Premier"))
        model.onAction(BubbleAction.Publish)

        assertEquals(UiText.Resource(R.string.error_api_community_terms_required), model.uiState.value.message)
        assertEquals("Premier", model.uiState.value.draft.text)
        assertEquals(false, model.uiState.value.published)
        assertEquals(emptyList<String?>(), received)
    }
}
