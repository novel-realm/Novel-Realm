package com.novelrealm.mobile.feature.socialfeed.bubble

import com.novelrealm.client.api.ComposerApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.ComposerContextResponse
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SuggestedChapter
import com.novelrealm.client.model.UpdateSocialPostRequest
import com.novelrealm.mobile.core.data.communitybook.OpenedBook
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.communitypick.LinkAnswer
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.communitypick.linkNovel
import com.novelrealm.mobile.core.data.communitypick.readNovel
import com.novelrealm.mobile.core.data.composer.ComposerDraftStore
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.composer.PostSources
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.publication.PostEdits
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.rules.TemporaryFolder

internal open class BubbleViewModelBaseTest {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val fixture = runBlocking { DatabaseFixture.open() }
    protected val tides = runBlocking { fixture.readNovel("Les Marées d'Ardent", 12, read = 9) }
    protected val novel = SelectedNovel(tides.novel.id, tides.novel.title, null, null)

    protected var offline = false
    protected var accepted = true
    protected var gate: CompletableDeferred<Unit>? = null

    /** Each post the server received, and its words, in the order they arrived. */
    protected val requests = mutableListOf<CreateSocialPostRequest>()
    protected val received = mutableListOf<String?>()

    protected val updates = mutableListOf<UpdateSocialPostRequest>()
    protected var linkGate: CompletableDeferred<Unit>? = null
    protected var linked = LinkAnswer(LinkedBook(30, 33, 333))

    private val publication = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
        override suspend fun updateSocialPost(id: Long, updateSocialPostRequest: UpdateSocialPostRequest):
            SocialPostResponse {
            updates += updateSocialPostRequest
            gate?.await()

            if (offline) throw IOException("offline")

            return socialPost(id, text = updateSocialPostRequest.text).copy(edited = true, mine = true)
        }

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
    protected var io: CoroutineContext? = null

    protected val posts = SocialPublicationRepository(unusedApi(), unusedApi(), publication, unusedApi(), unusedApi())

    protected val outbox by lazy {
        PostOutboxRepository(CoroutineScope(dispatcher.dispatcher),
            PostDraftStore(folder.root, { account?.toString() }, "outbox"),
            OutboxServers(ComposerRepository(unusedApi(), unusedApi()), posts),
            io = io ?: dispatcher.dispatcher)
    }

    protected val earlier by lazy { PostDraftStore(folder.root, { "7" }, "draft") }
    private val stored by lazy {
        LocalDraftStore(CoroutineScope(dispatcher.dispatcher), { folder.root.resolve("drafts") }) { account }
    }

    protected var account: Long? = 7L

    protected fun drafts() = ComposerDraftStore(stored.open(), earlier)

    protected fun kept(): PostDraft? = runBlocking { drafts().load() }

    /** The review of « Les Marées d'Ardent », the work 30 of the server, as its reviews open the composer with it. */
    protected fun sharedReview(): BubbleNavigation.Entry {
        runBlocking { fixture.linkNovel(tides.novel.id, serverNovelId = 30) }

        return BubbleNavigation.Review(9, DraftReview(serverNovelId = 30, rating = 4, body = "A slow start"))
    }

    protected fun model(entry: BubbleNavigation.Entry? = BubbleNavigation.Feed): BubbleViewModel {
        val composer = object : ComposerApi by unusedApi<ComposerApi>() {
            override suspend fun context() = ComposerContextResponse(
                SuggestedChapter(90, 9, null, null, 3, null, "Les Marées d'Ardent"), null, true, null, accepted)
        }

        val repository = ComposerRepository(composer, unusedApi())

        val sources = PostSources(CommunityPickRepository(fixture.handler), { AvatarIdentity(7, "Mira", null) },
            { error("No mention lookup") }, { _, _ -> error("No GIF picker") },
            PostEdits(posts, { OpenedBook.Novel(tides.novel.id) }, { _, _ ->
                linkGate?.await()
                linked
            }), CardSource::of)

        return BubbleViewModel(repository, drafts(), outbox, sources).apply {
            if (entry != null) onAction(BubbleAction.Start(entry))
        }
    }
}
