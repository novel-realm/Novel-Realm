package com.novelrealm.mobile.feature.socialfeed.bubble

import android.graphics.Bitmap
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.data.composer.PostSources
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel

/** The shell lends the bubble its printer and drawers. Opening it never changes the back stack. */
class BubbleNavigation(
    val printCard: suspend (DraftCard, Int) -> Bitmap?,
    val attachments: AttachmentPanel,
    val member: (Long) -> Unit,
    val published: () -> Unit,
) {
    class Host(internal val dock: BubbleDock, internal val dismiss: () -> Unit, val open: (Entry) -> Unit)

    sealed interface Entry
    data object Feed : Entry
    data class Card(val card: DraftCard) : Entry
    data class Review(val id: Long, val review: DraftReview) : Entry
    data class Edit(val post: SocialPostResponse) : Entry
    data class Outbox(val key: String) : Entry
}

internal suspend fun BubbleNavigation.Entry.attach(draft: PostDraft, sources: PostSources): PostDraft = when (this) {
    is BubbleNavigation.Card -> draft.withCard(card)
    is BubbleNavigation.Review -> draft.withReview(id, sources.reviewOf(review))
    else -> draft
}
