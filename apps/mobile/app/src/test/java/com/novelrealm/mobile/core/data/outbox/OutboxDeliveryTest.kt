package com.novelrealm.mobile.core.data.outbox

import com.novelrealm.client.api.SocialMediaApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.SocialMediaResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.data.communitypick.AwaitNovelLink
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.SeededNovel
import com.novelrealm.mobile.core.data.communitypick.linkChapter
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.DraftBook
import com.novelrealm.mobile.core.data.composer.DraftImage
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.testing.unusedApi
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_CONFLICT
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.MultipartBody
import org.junit.Assert.assertEquals
import org.junit.Test

class OutboxDeliveryTest {

    /** What the sending of a post did, in order: the sync flushed, the link lane asked, the post published. */
    private val steps = mutableListOf<String>()
    private val requests = mutableListOf<CreateSocialPostRequest>()
    private val phases = mutableListOf<OutboxPhase>()

    private val draft = PostDraft(text = "Deux pages", images = listOf(DraftImage("absent-1.jpg", 10, 10, mediaId = 4),
        DraftImage("absent-2.jpg", 10, 10, mediaId = 5)))
    private val keys = mutableListOf<String>()
    private val published = mutableListOf<SocialPostResponse?>()
    private var shared = 0
    private var refusals = ArrayDeque<Exception>()
    private val media = object : SocialMediaApi by unusedApi<SocialMediaApi>() {
        override suspend fun upload(image: MultipartBody.Part): SocialMediaResponse {
            steps += "image"

            return SocialMediaResponse(colour = 0, height = 10, id = 10L + steps.size, url = "image", width = 10)
        }
    }

    private val publication = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
        override suspend fun publish(idempotencyKey: String, createSocialPostRequest: CreateSocialPostRequest):
            SocialPostResponse {
            steps += "post"
            requests += createSocialPostRequest
            keys += idempotencyKey
            refusals.removeFirstOrNull()?.let { throw it }

            return socialPost(1, text = createSocialPostRequest.text)
        }
    }

    private val track = object : OutboxTrack {
        override fun holds() = true

        override fun phase(phase: OutboxPhase) {
            phases += phase
        }

        override fun uploaded(draft: PostDraft) = Unit

        override fun published(post: SocialPostResponse?) {
            published += post
        }

        override fun alreadyShared() {
            shared++
        }
    }

    /** Sends [draft], the link lane giving [tides] the server's work 30 and its chapter 3 the id 303 when [links]. */
    private suspend fun send(fixture: DatabaseFixture, tides: SeededNovel, draft: PostDraft, links: Boolean = true) {
        val await = AwaitNovelLink(CommunityPickRepository(fixture.handler), { novelId ->
            steps += "link"

            if (links) {
                fixture.linkNovel(novelId, 30, 33)
                fixture.linkChapter(tides.chapter(3).id, 303)
            }
        }, { steps += "flush" }, budget = 1.seconds)

        val servers = OutboxServers(ComposerRepository(unusedApi(), unusedApi()),
            publications(), OutboxSteps(links = await::await))

        OutboxDelivery(draft, servers, track).run()
    }

    private fun book(tides: SeededNovel) = DraftBook("Les Marées", localNovelId = tides.novel.id,
        localChapterId = tides.chapter(3).id, chapterNumber = 3.0)

    @Test
    fun thePostWaitsForItsPictureAndUsesTheReturnedId() = runTest {
        val card = DraftCard(42, CardPassage("Rain", 1, "Story", null, 7, ""), print = CardPrint(local = "file"))
        val post = PostDraft(card = card)
        var result: ApiResult<Long?> = ApiResult.Error(null, "offline")
        val upload = OutboxSteps(cards = { quoteId, print ->
            steps += "$quoteId/${print.local}"
            result
        })

        val servers = OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications(), upload)

        OutboxDelivery(post, servers, track).run()
        assertEquals(emptyList<CreateSocialPostRequest>(), requests)

        result = ApiResult.Success(33L)
        OutboxDelivery(post, servers, track).run()

        assertEquals(listOf("42/file", "42/file", "post"), steps)
        assertEquals(33L, requests.single().printId)
    }

    @Test
    fun aPrintThatExpiredInTheQueueIsSentAgainWithTheSameAttachment() = runTest {
        val print = CardPrint(id = 33, recipe = CardRecipe(), local = "kept")
        val post = PostDraft(card = DraftCard(42, CardPassage("Rain", 1, "Story", null, 7, ""), print))
        val upload = OutboxSteps(cards = { quoteId, original ->
            assertEquals(print, original)
            steps += "$quoteId/${original.local}"

            ApiResult.Success(90L)
        })

        val servers = OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications(), upload)
        refusals += refusal(HTTP_NOT_FOUND, "QUOTE_PRINT_NOT_FOUND")

        OutboxDelivery(post, servers, track).run()

        assertEquals(listOf("post", "42/kept", "post"), steps)
        assertEquals(listOf(33L, 90L), requests.map { it.printId })
        assertEquals(listOf(post.key, post.key), keys)
        assertEquals(1, published.size)
    }

    @Test
    fun aPostOnANovelOfThePhoneFlushesTheSyncThenLinksItThenPublishesByTheServersIds() = runTest {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Les Marées", 5, read = 3)

        send(fixture, tides, PostDraft(text = "Le phare", book = book(tides)))

        assertEquals(listOf("flush", "link", "post"), steps)
        assertEquals(listOf(30L, 303L), requests.map { it.novelId } + requests.map { it.chapterId })
    }

    @Test
    fun aDraftOnANovelTheServerCannotLinkWaitsForARetryAndPublishesNothing() = runTest {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Les Marées", 5, read = 3)

        send(fixture, tides, PostDraft(text = "Le phare", book = book(tides)), links = false)

        assertEquals(listOf("flush", "link"), steps)
        assertEquals(listOf<OutboxPhase>(OutboxPhase.Failed(PostFailure.Unlinked(LinkStanding.DELAYED))), phases)
        assertEquals(emptyList<CreateSocialPostRequest>(), requests)
    }

    @Test
    fun aPostOnTheWholeNovelOrWithoutBookNamesNoChapter() = runTest {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Les Marées", 5, read = 3)

        send(fixture, tides, PostDraft(text = "Tout le roman", book = book(tides).copy(wholeNovel = true)))
        send(fixture, tides, PostDraft(text = "Sans livre"))

        assertEquals(listOf("flush", "link", "post", "post"), steps)
        assertEquals(listOf(30L to null, null to null), requests.map { it.novelId to it.chapterId })
    }

    @Test
    fun imagesTheServerDroppedGoOnceMoreFromTheDeviceUnderTheSameKey() = runTest {
        refusals += refusal(HTTP_BAD_REQUEST, "IMAGE_EXPIRED")

        deliver(draft)

        assertEquals(listOf("post", "image", "image", "post"), steps)
        assertEquals(listOf(4L, 5L, 12L, 13L), requests.flatMap { it.media.orEmpty() }.map { it.id })
        assertEquals(listOf(draft.key, draft.key), keys)
        assertEquals(1, published.size)
        assertEquals(emptyList<OutboxPhase>(), phases.filterIsInstance<OutboxPhase.Failed>())
    }

    @Test
    fun imagesRefusedAgainRightAfterTheirUploadLeaveThePostToTheMember() = runTest {
        repeat(2) { refusals += refusal(HTTP_BAD_REQUEST, "IMAGE_EXPIRED") }

        deliver(draft)

        assertEquals(listOf("post", "image", "image", "post"), steps)
        assertEquals(1, phases.filterIsInstance<OutboxPhase.Failed>().size)
        assertEquals(emptyList<SocialPostResponse?>(), published)
    }

    @Test
    fun aPostWhoseAnswerCannotBeReadIsOnTheServerAndNotAFailure() = runTest {
        refusals += SerializationException("newer contract")

        deliver(PostDraft(text = "En ligne"))

        assertEquals(listOf<SocialPostResponse?>(null), published)
        assertEquals(emptyList<OutboxPhase>(), phases)
    }

    @Test
    fun aReviewAlreadyInTheFeedLeavesTheQueueWithoutAFailureNorANewPost() = runTest {
        refusals += refusal(HTTP_CONFLICT, "REVIEW_ALREADY_POSTED")

        deliver(PostDraft(reviewId = 9))

        assertEquals(listOf<Long?>(9L), requests.map { it.reviewId })
        assertEquals(1, shared)
        assertEquals(emptyList<OutboxPhase>(), phases)
        assertEquals(emptyList<SocialPostResponse?>(), published)
    }

    @Test
    fun wordsWrittenWithAReviewAlreadyInTheFeedStayInTheQueueWithTheReason() = runTest {
        refusals += refusal(HTTP_CONFLICT, "REVIEW_ALREADY_POSTED")

        deliver(PostDraft(text = "Read it in one night", reviewId = 9))

        val failure = (phases.single() as OutboxPhase.Failed).reason as PostFailure.Request
        assertEquals("REVIEW_ALREADY_POSTED", failure.error.reason)
        assertEquals(0, shared)
    }

    private suspend fun deliver(draft: PostDraft) =
        OutboxDelivery(draft, OutboxServers(ComposerRepository(unusedApi(), media), publications()), track).run()

    private fun publications() =
        SocialPublicationRepository(unusedApi(), unusedApi(), publication, unusedApi(), unusedApi())
}
