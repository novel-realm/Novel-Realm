package com.novelrealm.mobile.core.data.review

import com.novelrealm.client.model.ReviewResponse
import kotlinx.serialization.Serializable

/** A null mark leaves the current decision to the server, including drafts saved before the tool existed. */
@Serializable
data class ReviewDraft(val reviewId: Long?, val rating: Int, val body: String, val spoiler: Boolean? = null) {
    internal fun repeats(saved: ReviewResponse?): Boolean =
        rating == (saved?.rating ?: 0) && body == saved?.body.orEmpty() &&
            (spoiler == null || spoiler == (saved?.spoiler ?: false))

    internal fun isPublished(saved: ReviewResponse?): Boolean = copy(body = body.trim()).repeats(saved)
}
