package com.novelrealm.mobile.di

import android.content.Context
import com.novelrealm.client.api.ComposerApi
import com.novelrealm.client.api.MemberSafetyApi
import com.novelrealm.client.api.PostCommentApi
import com.novelrealm.client.api.PostConversationApi
import com.novelrealm.client.api.PostLikeApi
import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.client.api.ProfileApi
import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.api.SocialMediaApi
import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.mobile.core.data.card.store.session.CardDevice
import com.novelrealm.mobile.core.data.card.store.session.CardLibrary
import com.novelrealm.mobile.core.data.comments.post.PostDiscussionStore
import com.novelrealm.mobile.core.data.composer.ComposerDraftStore
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.DraftImageEncoder
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.library.toggle.BookLibrary
import com.novelrealm.mobile.core.data.likes.LikesRepository
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.OutboxSteps
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.PostViewer
import com.novelrealm.mobile.core.data.publication.SocialFeedRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.designsystem.connectivity.networkChanges
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import retrofit2.Retrofit

/**
 * What the posts of the Fil need: the composer's server, its draft and images on the device, and the outbox that
 * sends a post in the scope of the application, so that leaving the composer never stops it. [steps] give the server
 * the card of a quote before its post, so that the post shows the card on screen, and the server's ids of its book.
 */
class PublishingGraph internal constructor(
    private val context: Context,
    private val retrofit: Retrofit,
    socialFeed: SocialFeedApi,
    scope: CoroutineScope,
    sessions: SessionStore,
    private val steps: OutboxSteps,
) {
    // Found on first use, which the start makes off the main thread through the outbox
    private val folder by lazy { File(context.filesDir, "composer") }
    private val account = { sessions.userId()?.toString() }

    val feed by lazy { SocialFeedRepository(socialFeed) }

    internal fun discussion(composer: DiscussionComposerStore, notifications: NotificationRepository) =
        PostDiscussionStore(retrofit.create(PostCommentApi::class.java), composer, localDrafts.open(), notifications,
            publications.heartLocks)

    val publications by lazy {
        SocialPublicationRepository(socialFeed, retrofit.create(PostConversationApi::class.java),
            retrofit.create(SocialPublicationApi::class.java), retrofit.create(MemberSafetyApi::class.java),
            retrofit.create(PostModerationApi::class.java)).also {
                sessions.register(it.reportReceipts)
                sessions.register(it.hiddenFromPage)
            }
    }

    val likes by lazy { LikesRepository(retrofit.create(PostLikeApi::class.java), publications.heartLocks) }

    val repository by lazy {
        ComposerRepository(retrofit.create(ComposerApi::class.java), retrofit.create(SocialMediaApi::class.java),
            retrofit.create(ProfileApi::class.java), images)
    }

    private val earlierDrafts by lazy { PostDraftStore(folder, account, "draft") }
    private val draftFolders by lazy { File(context.noBackupFilesDir, "drafts") }
    internal val localDrafts by lazy {
        LocalDraftStore(scope, { draftFolders }, sessions::userId)
    }

    private val queued by lazy { PostDraftStore(folder, account, "outbox") }

    /** The post the account signed in now is writing: the draft stays its own if the session ends meanwhile. */
    fun openDraft() = ComposerDraftStore(localDrafts.open(), earlierDrafts)

    /**
     * Deletes the pictures a run of the app before [startedAt] left without a post. A post can move between the two
     * folders meanwhile, and always reaches the second before it leaves the first: reading the queue again finds it.
     */
    suspend fun sweepImages(startedAt: Long) = images.sweep(startedAt, listOf(folder, draftFolders, folder))

    internal fun waitingCards(id: Long) = buildList {
        fun queuedCards() = queued.loadQueue(id.toString()).mapNotNull { it.card?.print }

        addAll(queuedCards())
        addAll(ComposerDraftStore.stored(localDrafts, id).mapNotNull { it.card?.print })
        addAll(queuedCards())
    }

    internal suspend fun forget(id: Long) {
        ComposerDraftStore.pictures(localDrafts, id).forEach { it.delete() }
        localDrafts.erase(id)
        earlierDrafts.erase(id.toString())
        queued.erase(id.toString())
    }

    val images by lazy { DraftImageEncoder(context.applicationContext, File(folder, "images"), Dispatchers.IO) }

    val outbox by lazy {
        PostOutboxRepository(scope, queued, OutboxServers(repository, publications, steps),
            sessions.isAuthenticated, network = networkChanges(context)).also(sessions::register)
    }
}

internal fun AppContainer.buildCards(context: Context): CardLibrary {
    val device = CardDevice(context, folders, cardMediaRepository, Dispatchers.IO, appScope)

    return CardLibrary(device, sessionStore, network::cards).also(sessionStore::register)
}

internal fun AppContainer.startCards(startedAt: Long) = cards.start(foreground.entries, startedAt) { owner ->
    composer.waitingCards(owner) + messageDrafts.waitingCards(owner)
}

internal fun AppContainer.buildPostViewer() = PostViewer(relationshipRepository, memberRepository,
    BookLibrary.Factory(communityBooks, explorer.browseFavoriteRepository), notificationRepository)
    .also(sessionStore::register)
