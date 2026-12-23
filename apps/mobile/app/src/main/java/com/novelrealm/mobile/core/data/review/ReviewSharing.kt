package com.novelrealm.mobile.core.data.review

import com.novelrealm.mobile.core.data.outbox.OutboxPost
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The publication of a review in the feed, which leaves with the other posts: closing the reviews never stops it. */
class ReviewSharing(private val outbox: PostOutboxRepository) {
    /** The post of the review [id] while the outbox holds it: waiting, on its way or failed. */
    fun waiting(id: Long): Flow<OutboxPost?> = outbox.posts.map { it.sharing(id) }.distinctUntilChanged()

    /** A publication that failed goes again under its own key, so that a lost answer never posts the review twice. */
    suspend fun retry(id: Long) {
        outbox.offMain { posts.value.sharing(id)?.let { send(it.draft) } }
    }

    /**
     * The review is gone: its publication, if it failed, has nothing left to publish, unless the member wrote words
     * with it, which wait in the Fil until they send them alone or give them up.
     */
    fun forget(id: Long) {
        outbox.posts.value.sharing(id)?.takeIf { it.draft.text.isBlank() }?.let { outbox.abandon(it.key) }
    }

    private fun List<OutboxPost>.sharing(id: Long) = find { it.draft.reviewId == id }
}
