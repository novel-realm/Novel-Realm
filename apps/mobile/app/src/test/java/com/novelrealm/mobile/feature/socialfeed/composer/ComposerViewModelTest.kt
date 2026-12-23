package com.novelrealm.mobile.feature.socialfeed.composer

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.api.ComposerApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.ComposerContextResponse
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SuggestedChapter
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.communitypick.markRead
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.data.composer.ComposerDraftStore
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.passage.QuoteRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.feature.socialfeed.composertools.AudienceLine
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ComposerViewModelTest {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    /** The phone: « Les Marées d'Ardent » read to its chapter 9 lately, « Kill the Sun » to its chapter 40 before. */
    private val fixture = runBlocking { DatabaseFixture.open() }
    private val tides = runBlocking { fixture.readNovel("Les Marées d'Ardent", 12, read = 9) }
    private val sun = runBlocking {
        fixture.readNovel("Kill the Sun", 45).also { fixture.markRead(it.chapter(40), SEED_TIME - 2.hours) }
    }

    private var offline = false
    private var accepted = true
    private var handle: SavedStateHandle? = null
    private var gate: CompletableDeferred<Unit>? = null

    /** Each post the server received, and its words, in the order they arrived. */
    private val requests = mutableListOf<CreateSocialPostRequest>()
    private val received = mutableListOf<String?>()

    private val publication = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
        override suspend fun publish(idempotencyKey: String, createSocialPostRequest: CreateSocialPostRequest):
            SocialPostResponse {
            gate?.await()
            requests += createSocialPostRequest
            received += createSocialPostRequest.text

            if (offline) throw IOException("offline")

            return socialPost(received.size.toLong(), text = createSocialPostRequest.text)
        }
    }

    // The queue is written on the main dispatcher of the test, at once, unless a test holds it.
    private var io: CoroutineContext? = null

    private val outbox by lazy {
        PostOutboxRepository(CoroutineScope(dispatcher.dispatcher), PostDraftStore(folder.root, { "A" }, "outbox"),
            OutboxServers(ComposerRepository(unusedApi(), unusedApi()),
                SocialPublicationRepository(unusedApi(), unusedApi(), publication, unusedApi(), unusedApi())),
            io = io ?: dispatcher.dispatcher)
    }

    private val earlier by lazy { PostDraftStore(folder.root, { "7" }, "draft") }
    private val stored by lazy {
        LocalDraftStore(CoroutineScope(dispatcher.dispatcher), { folder.root.resolve("drafts") }) { account }
    }

    private var account: Long? = 7L

    private fun drafts() = ComposerDraftStore(stored.open(), earlier)

    private fun kept(): PostDraft? = runBlocking { drafts().load() }

    @Test
    fun aPostPublishedWhileAnotherIsOnItsWayWaitsItsTurnAndBothReachTheServer() {
        gate = CompletableDeferred()

        val first = model()
        first.onAction(ComposerAction.Write("Premier"))
        first.onAction(ComposerAction.Publish)

        val second = model()
        second.onAction(ComposerAction.Write("Second"))
        second.onAction(ComposerAction.Publish)

        val closed = second.uiState.value.closed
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
        model.onAction(ComposerAction.Write("Ailleurs"))
        model.onAction(ComposerAction.Publish)

        val beforeTheWrite = outbox.posts.value.size to model.uiState.value.closed
        held.scheduler.advanceUntilIdle()

        assertEquals((0 to false) to true, beforeTheWrite to model.uiState.value.closed)
    }

    @Test
    fun aTapOnAFailedPostOpensItAndLeavingKeepsItInItsRowBesideTheKeptDraft() {
        offline = true

        val failed = PostDraft(text = "Échoué")
        outbox.send(failed)
        drafts().save(PostDraft(text = "Brouillon"))

        val model = model(ComposerRoute(outboxKey = failed.key))
        val opened = model.uiState.value.draft
        model.onAction(ComposerAction.Write(""))
        model.onAction(ComposerAction.Write("Échoué, corrigé"))

        assertEquals(failed, opened)
        assertEquals(listOf(failed.copy(text = "Échoué, corrigé")), outbox.posts.value.map { it.draft })
        assertEquals("Brouillon", kept()?.text)
    }

    @Test
    fun theDraftIsKeptAsItIsWrittenForTheAccountThatOpenedTheComposer() {
        val model = model()
        model.onAction(ComposerAction.Write("Mot à mot"))
        assertEquals("Mot à mot", kept()?.text)

        account = null
        model.onAction(ComposerAction.Write("Session finie"))
        account = 8L
        assertNull(kept())

        account = 7L
        assertEquals("Mot à mot", model().uiState.value.draft.text)
    }

    @Test
    fun theDraftOfTheVersionBeforeMovesToItsNewPlaceOnce() {
        earlier.saveQueue(listOf(PostDraft(text = "D'avant")), "7")

        val model = model()
        assertEquals("D'avant", model.uiState.value.draft.text)
        assertEquals(emptyList<PostDraft>(), earlier.loadQueue("7"))

        model.onAction(ComposerAction.Write(""))
        assertNull(kept())
    }

    @Test
    fun aCardRemovedDoesNotComeBackOnceAndroidRestoresTheComposer() {
        val passage = CardPassage("Le phare", 3, "Les Marées d'Ardent", null, 9, "Le phare")
        handle = saved(ComposerRoute.withCard(4L, passage))

        val model = model()
        assertEquals(4L, model.uiState.value.draft.card?.quoteId)
        model.onAction(ComposerAction.RemoveCard)
        model.onAction(ComposerAction.Write("Sans carte"))

        val restored = model().uiState.value.draft
        assertEquals("Sans carte" to null, restored.text to restored.card)
    }

    @Test
    fun aReviewJoinsTheDraftThatWaitedAndLeavesWithItsWordsAndItsMarkAlone() {
        val picture = DraftImage(folder.newFile("waiting.jpg").path, 800, 600)
        drafts().save(PostDraft(text = "Read it in one night", images = listOf(picture), spoiler = true))

        val model = model(sharedReview())
        val opened = model.uiState.value
        model.onAction(ComposerAction.Publish)

        val sent = requests.single()
        assertEquals("Les Marées d'Ardent" to "A slow start", opened.draft.review?.run { title to body })
        assertFalse(opened.canAddImages || opened.canAddCard || opened.canAnchor)
        assertEquals(CreateSocialPostRequest(reviewId = 9, spoiler = true, text = "Read it in one night"), sent)
        assertEquals(PostDraft(key = kept()?.key.orEmpty(), images = listOf(picture)), kept())
        assertTrue(File(picture.path).exists())
    }

    @Test
    fun aReviewTakenOffGivesBackWhatWaitedBehindItAndDoesNotComeBack() {
        handle = saved(sharedReview())
        drafts().save(PostDraft(text = "Prologue", images = listOf(DraftImage("/tmp/a.jpg", 800, 600))))

        val model = model()
        model.onAction(ComposerAction.RemoveReview)

        val restored = model().uiState.value.draft
        assertEquals(listOf(null, null, 1), restored.run { listOf(reviewId, review, images.size) })
        assertEquals("Prologue", kept()?.text)
    }

    @Test
    fun aReviewSharedWithoutANetworkWaitsInTheOutboxAndNothingStaysInTheComposer() {
        offline = true

        val model = model(sharedReview())
        model.onAction(ComposerAction.Write("Read it in one night"))
        model.onAction(ComposerAction.Publish)

        val failed = outbox.posts.value.single().draft
        val edited = model(ComposerRoute(outboxKey = failed.key)).uiState.value.draft
        assertEquals(9L to "Read it in one night", failed.reviewId to failed.text)
        assertEquals("A slow start", edited.review?.body)
        assertNull(kept())
    }

    /** The review of « Les Marées d'Ardent », the work 30 of the server, as its reviews open the composer with it. */
    private fun sharedReview(): ComposerRoute {
        runBlocking { fixture.linkNovel(tides.novel.id, serverNovelId = 30) }

        return ComposerRoute.withReview(9, DraftReview(serverNovelId = 30, rating = 4, body = "A slow start"))
    }

    @Test
    fun opensWithNothingLinkedThoughTheServerSuggestsTheChapterReadLast() {
        val model = model()

        assertTrue(model.uiState.value.loaded)
        assertNull(model.uiState.value.draft.book)
        assertNull(model.uiState.value.bookCard)
        assertNull(model.uiState.value.audience)
    }

    @Test
    fun theSheetListsTheNovelsReadLastOnThePhoneAndATapLinksOneAtTheChapterReadLast() {
        val model = model()

        model.onAction(ComposerAction.Open(ComposerSheet.Book))

        val listed = model.uiState.value
        model.onAction(ComposerAction.PickBook(listed.recent.orEmpty().first()))

        assertEquals(listOf("Les Marées d'Ardent", "Kill the Sun"), listed.recent?.map { it.title })

        assertNull(model.uiState.value.sheet)
        assertEquals(tides.chapter(9).id, model.uiState.value.draft.book?.localChapterId)
        assertEquals(UiText.Raw("Chapter 9"), model.uiState.value.bookCard?.line)
        assertEquals(AudienceLine(UiText.Resource(R.string.feed_spoiler_chapter_audience, listOf("9"))),
            model.uiState.value.audience)
    }

    @Test
    fun aSearchListsTheNovelsOfThePhoneFoundAndATapLinksTheLastChapterRead() {
        val model = model()
        model.onAction(ComposerAction.Open(ComposerSheet.Book))

        model.onAction(ComposerAction.SearchNovels("kill"))
        dispatcher.dispatcher.scheduler.advanceUntilIdle()

        val searched = model.uiState.value
        model.onAction(ComposerAction.PickBook(searched.linkable.orEmpty().single()))

        assertEquals(listOf(sun.novel.id), searched.linkable?.map { it.novelId })
        assertEquals(sun.novel.id, model.uiState.value.draft.book?.localNovelId)
        assertEquals(sun.chapter(40).id, model.uiState.value.draft.book?.localChapterId)
        assertEquals(UiText.Raw("Chapter 40"), model.uiState.value.bookCard?.line)
    }

    @Test
    fun theChapterSheetListsTheChaptersOfThePhoneAndWidensThePostToTheWholeNovel() {
        val model = model()
        model.onAction(ComposerAction.Open(ComposerSheet.Book))
        model.onAction(ComposerAction.PickBook(model.uiState.value.recent.orEmpty().first()))

        model.onAction(ComposerAction.Open(ComposerSheet.Chapter))

        val chapters = model.uiState.value.chapters
        model.onAction(ComposerAction.PickChapter(null))

        assertEquals((12 downTo 1).map { tides.chapter(it).id }, chapters?.map { it.chapterId })
        assertEquals(UiText.Resource(R.string.ui_chapter_whole_novel_label), model.uiState.value.bookCard?.line)
        assertNull(model.uiState.value.audience)
        assertNull(model.uiState.value.draft.request().chapterId)
    }

    @Test
    fun theSpoilerToggleDeclaresThePostAndSaysItIsHiddenFromEveryone() {
        val model = model()
        model.onAction(ComposerAction.Write("Le phare était la clé"))

        model.onAction(ComposerAction.ToggleSpoiler)

        val declared = model.uiState.value
        model.onAction(ComposerAction.ToggleSpoiler)

        assertEquals(true, declared.draft.request().spoiler)
        assertEquals(true, declared.audience?.declared)
        assertNull(model.uiState.value.draft.request().spoiler)
        assertNull(model.uiState.value.audience)
    }

    @Test
    fun aPostKeptBackByTheRulesOfTheCommunityStaysInTheComposerWhichSaysWhatItNeeds() {
        accepted = false

        val model = model()
        model.onAction(ComposerAction.Write("Premier"))
        model.onAction(ComposerAction.Publish)

        assertEquals(UiText.Resource(R.string.error_api_community_terms_required), model.uiState.value.message)
        assertEquals("Premier", model.uiState.value.draft.text)
        assertEquals(false, model.uiState.value.closed)
        assertEquals(emptyList<String?>(), received)
    }

    private fun model(route: ComposerRoute = ComposerRoute()): ComposerViewModel {
        val composer = object : ComposerApi by unusedApi<ComposerApi>() {
            override suspend fun context() = ComposerContextResponse(
                SuggestedChapter(90, 9, null, null, 3, null, "Les Marées d'Ardent"), null, true, null, accepted)
        }

        val repository = ComposerRepository(composer, unusedApi())
        val quotes = QuoteRepository(unusedApi(), unusedApi())

        return ComposerViewModel(saved(route), repository, drafts(), outbox, quotes,
            CommunityPickRepository(fixture.handler))
    }

    private fun saved(route: ComposerRoute) = handle ?: SavedStateHandle(mapOf(
        ComposerRoute::outboxKey.name to route.outboxKey, ComposerRoute::quoteId.name to route.quoteId,
        ComposerRoute::passage.name to route.passage, ComposerRoute::reviewId.name to route.reviewId,
        ComposerRoute::review.name to route.review))
}
