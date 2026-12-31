package com.novelrealm.mobile.core.data.outbox

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.isConnectionFailure
import java.io.File
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The queue of posts sent after the composer closed, in the scope of the application. Each post goes out in turn, in
 * the order it was published, under the key of its draft; a failed post waits for « Réessayer » without holding back
 * the next ones. The queue stays on the device until the server has each post, so a failure, a retry or a restart
 * never loses one nor posts it twice. [drafts] is the slot of the outbox, not the composer's.
 *
 * A post belongs to the account that sent it: when the session ends, its delivery stops and the queue waits in that
 * account's slot, and [signedIn] reloads the outbox for whoever signs in next, so no account sees or sends another's.
 */
class PostOutboxRepository(
    private val scope: CoroutineScope,
    private val drafts: PostDraftStore,
    private val servers: OutboxServers,
    signedIn: Flow<Boolean> = emptyFlow(),
    private val io: CoroutineContext = Dispatchers.IO,
    network: Flow<Boolean> = flowOf(true),
) : SessionScoped {
    private val lock = Any()

    private var owner: String? = drafts.owner()

    /** Changes with each sign-out and each change of account, which a delivery started before stops at. */
    private var session = 0
    private var delivery: Job? = null
    private var online = false

    private val state = MutableStateFlow(drafts.restored(owner))

    /** The posts on their way or failed, the oldest first. */
    val posts: StateFlow<List<OutboxPost>> = state.asStateFlow()

    private val unreadable = MutableSharedFlow<Unit>(extraBufferCapacity = ARRIVALS_BUFFER)

    /** Each post the server took with an answer this version cannot read: only a new page of the Fil shows it. */
    val sentUnread: SharedFlow<Unit> = unreadable.asSharedFlow()

    init {
        scope.launch { signedIn.collect { follow() } }
        scope.launch {
            network.collect { available ->
                synchronized(lock) {
                    online = available

                    if (available) {
                        follow()
                        pump()
                    }
                }
            }
        }
    }

    /**
     * Puts [draft] at the end of the queue, or back in its place when it is a failed post changed in the composer;
     * false if it cannot be saved, sent under this account or is already on its way.
     */
    fun send(draft: PostDraft, account: String? = drafts.owner()): Boolean = synchronized(lock) {
        follow()

        if (account == null || owner != account || !draft.canPublish) return false

        val held = state.value.find { it.key == draft.key }

        if (held?.phase is OutboxPhase.Sending) return false

        val queued = OutboxPost(draft.copy(earlierVersionPublished = false, removedSincePublished = false),
            OutboxPhase.Queued)

        val next = if (held == null) state.value + queued else state.value.replaced(draft.key) { queued }

        if (!commit(next, requireSaved = true)) return false

        held?.let { forgetImages(it.draft, draft) }
        pump()

        true
    }

    /** Runs [change], which the queue writes to its file, off the main thread. */
    suspend fun <T> offMain(change: PostOutboxRepository.() -> T): T = withContext(io) { change() }

    fun retry(key: String) {
        synchronized(lock) {
            follow()

            if (state.value.none { it.key == key && it.canRetry }) return

            commit(state.value.replaced(key) { it.copy(phase = OutboxPhase.Queued) })
            pump()
        }
    }

    /** The member gives up the failed post: its draft and images go. */
    fun abandon(key: String) {
        synchronized(lock) {
            follow()

            val failed = state.value.failed(key) ?: return

            commit(state.value.filterNot { it.key == key })
            forgetImages(failed, null)
        }
    }

    /** The failed post [key] as it waits, for the composer to change it; null once it is gone. */
    fun held(key: String): PostDraft? = synchronized(lock) {
        follow()
        state.value.failed(key)
    }

    /** Keeps what the composer changed in the failed post, which waits on for « Réessayer »; emptied, it goes. */
    fun update(draft: PostDraft) {
        synchronized(lock) {
            follow()

            val failed = state.value.failed(draft.key) ?: return

            if (draft.isEmpty) return abandon(draft.key)

            val saved = commit(state.value.replaced(draft.key) { it.copy(draft = draft) })

            if (saved) forgetImages(failed, draft)
        }
    }

    /** The post being sent stops where it is, kept with what it already uploaded in its account's slot. */
    override fun onSessionEnded() {
        synchronized(lock) { switchTo(null) }
    }

    /**
     * Shows the queue of the account signed in now, if another account held the outbox. The account is read under the
     * lock: a sign-out clears it before calling [onSessionEnded], which then comes after any switch to the old one.
     */
    private fun follow() {
        synchronized(lock) {
            val account = drafts.owner()

            if (account != owner) switchTo(account)
        }
    }

    private fun switchTo(account: String?) {
        delivery?.cancel()
        delivery = null
        session++
        owner = account
        state.value = drafts.restored(account)
        pump()
    }

    private fun commit(posts: List<OutboxPost>, requireSaved: Boolean = false): Boolean {
        val saved = drafts.saveQueue(posts.map {
            if (!online && it.phase == OutboxPhase.Queued) it.draft.copy(waitingForNetwork = true) else it.draft
        }, owner)

        // The composer gives up its copy only after a durable handoff. Delivery can still finish on a full disk.
        if (saved || !requireSaved) state.value = posts

        return saved
    }

    /** Starts the next post waiting for its turn, unless one is on its way. */
    private fun pump() {
        if (!online || delivery != null) return

        val next = state.value.firstOrNull { it.phase == OutboxPhase.Queued } ?: return
        val track = Track(next.key, owner, session)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            OutboxDelivery(next.draft, servers, track).run()
            track.finished()
        }

        state.value = state.value.replaced(next.key) { it.copy(phase = OutboxPhase.Sending()) }
        delivery = job
        job.start()
    }

    /** The sending of post [key] for [account], in the session [started]. */
    private inner class Track(private val key: String, private val account: String?, private val started: Int) :
        OutboxTrack {
        override fun holds(): Boolean = synchronized(lock) { started == session }

        override fun phase(phase: OutboxPhase) {
            synchronized(lock) {
                if (!holds()) return

                if (phase !is OutboxPhase.Failed) {
                    state.value = state.value.replaced(key) { it.copy(phase = phase) }

                    return
                }

                commit(state.value.replaced(key) { it.failed(phase, online) })
            }
        }

        override fun uploaded(draft: PostDraft) {
            edit { posts -> posts.replaced(key) { it.copy(draft = draft) } }
        }

        override fun published(post: SocialPostResponse?) {
            synchronized(lock) {
                val draft = edit { posts -> posts.filterNot { it.key == key } }

                draft?.let { forgetImages(it, null) }

                if (!holds()) return

                if (post == null) unreadable.tryEmit(Unit)
            }
        }

        override fun alreadyShared() {
            edit { posts -> posts.filterNot { it.key == key } }
        }

        /** The next post goes, unless the session ended, which stopped the queue. */
        fun finished() {
            synchronized(lock) {
                if (!holds()) return

                delivery = null
                pump()
            }
        }

        /**
         * Changes the queue of the account that sent the post: the one shown while the session goes on, else the one
         * kept in its slot. Returns the draft of the post as it was.
         */
        private fun edit(change: (List<OutboxPost>) -> List<OutboxPost>): PostDraft? = synchronized(lock) {
            if (holds()) {
                val before = state.value.find { it.key == key }?.draft

                commit(change(state.value))

                return before
            }

            val kept = drafts.loadQueue(account).map { OutboxPost(it, OutboxPhase.Queued) }
            drafts.saveQueue(change(kept).map { it.draft }, account)

            kept.find { it.key == key }?.draft
        }
    }
}

private fun PostFailure.needsNetwork() = when (this) {
    is PostFailure.Request -> error.isConnectionFailure
    is PostFailure.Unlinked -> !standing.refused
    PostFailure.Interrupted -> false
}

/** Only a post waiting for a connection can resume without a decision from its author. */
private fun PostDraftStore.restored(account: String?): List<OutboxPost> = loadQueue(account).map {
    if (it.waitingForNetwork) OutboxPost(it.copy(waitingForNetwork = false), OutboxPhase.Queued)
    else OutboxPost(it, OutboxPhase.Failed(PostFailure.Interrupted))
}

private fun List<OutboxPost>.failed(key: String): PostDraft? =
    find { it.key == key && it.phase is OutboxPhase.Failed }?.draft

/** The images [before] held that [after] no longer does leave the device. */
private fun forgetImages(before: PostDraft, after: PostDraft?) {
    val kept = after?.images.orEmpty().mapTo(HashSet()) { it.path }

    before.images.filterNot { it.path in kept }.forEach { File(it.path).delete() }
}

private fun List<OutboxPost>.replaced(key: String, change: (OutboxPost) -> OutboxPost): List<OutboxPost> =
    map { if (it.key == key) change(it) else it }

private fun OutboxPost.failed(failure: OutboxPhase.Failed, online: Boolean): OutboxPost {
    val reason = failure.reason

    return when ((reason as? PostFailure.Request)?.error?.reason) {
        "POST_KEY_REUSED" -> OutboxPost(draft.keepUnsentEdits(), failure)
        "POST_REMOVED" -> OutboxPost(draft.keepRemoved(), failure)
        else -> copy(phase = if (!online && reason.needsNetwork()) OutboxPhase.Queued else failure)
    }
}

private const val ARRIVALS_BUFFER = 16
