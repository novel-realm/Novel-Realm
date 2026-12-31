package com.novelrealm.mobile.feature.socialfeed.bubble

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.PostSources
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import kotlinx.serialization.Serializable

/** The shell lends the bubble its drawers. Opening it never changes the back stack. */
class BubbleNavigation(
    val attachments: AttachmentPanel,
    val member: (Long) -> Unit,
    val published: () -> Unit,
) {
    class Host(internal val dock: BubbleDock, internal val dismiss: () -> Unit, val open: (Entry) -> Unit)

    @Serializable sealed interface Entry
    @Serializable data object Feed : Entry
    @Serializable sealed interface Share : Entry
    @Serializable data class Card(val card: DraftCard) : Share
    @Serializable data class Review(val id: Long, val review: DraftReview) : Share
    @Serializable data class Shared(val key: String) : Entry
    @Serializable data class Edit(val post: SocialPostResponse) : Entry
    @Serializable data class Outbox(val key: String) : Entry
}

internal suspend fun BubbleNavigation.Share.start(sources: PostSources): PostDraft = when (this) {
    is BubbleNavigation.Card -> PostDraft().withCard(card)
    is BubbleNavigation.Review -> PostDraft().withReview(id, sources.reviewOf(review))
}
