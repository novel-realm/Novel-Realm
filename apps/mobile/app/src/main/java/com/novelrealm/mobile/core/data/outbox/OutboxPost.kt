package com.novelrealm.mobile.core.data.outbox

import com.novelrealm.mobile.core.data.card.prints.delivery.PrintSender
import com.novelrealm.mobile.core.data.communitypick.LinkAnswer
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.network.ApiResult

/** Where a post of the outbox stands: waiting for its turn, on its way, or failed until the member acts on it. */
sealed interface OutboxPhase {
    data object Queued : OutboxPhase

    /** [progress], from 0 to 1, counts the bytes of the images sent; null while there is nothing to count. */
    data class Sending(val progress: Float? = null) : OutboxPhase

    data class Failed(val reason: PostFailure) : OutboxPhase
}

/** A post the outbox holds until the server has it, known by the key of its draft. */
data class OutboxPost(val draft: PostDraft, val phase: OutboxPhase) {
    val key: String get() = draft.key

    private val quoteAlreadyPosted: Boolean get() = phase is OutboxPhase.Failed &&
        phase.reason is PostFailure.Request && phase.reason.error.reason == "QUOTE_ALREADY_POSTED"

    val reviewQuote: Boolean get() = draft.card != null && (draft.earlierVersionPublished || quoteAlreadyPosted)

    val canRetry: Boolean get() = phase is OutboxPhase.Failed && !isPrivate && draft.canPublish &&
        !draft.earlierVersionPublished &&
        !draft.removedSincePublished && !reviewQuote

    /** Its novel is on a server of the reader, which no other try changes. */
    private val isPrivate: Boolean
        get() = (phase as? OutboxPhase.Failed)?.reason == PostFailure.Unlinked(LinkStanding.PERSONAL)
}

/**
 * Where a post goes: the images to the composer's server, the post to the publications, after the [steps] that
 * prepare it.
 */
class OutboxServers(
    val composer: ComposerRepository,
    val publications: SocialPublicationRepository,
    val steps: OutboxSteps = OutboxSteps(),
)

/** A post waits for the exact print in the draft and the server ids of its book. */
class OutboxSteps(
    val cards: PrintSender = PrintSender.unavailable,
    val links: suspend (novelId: Long, chapterId: Long?) -> LinkAnswer = { _, _ -> LinkAnswer(null) },
)

sealed interface PostFailure {
    data class Request(val error: ApiResult.Error) : PostFailure
    data object Interrupted : PostFailure

    /** The server does not name the book of the post, for [standing]: a retry asks the link lane again. */
    data class Unlinked(val standing: LinkStanding) : PostFailure
}
