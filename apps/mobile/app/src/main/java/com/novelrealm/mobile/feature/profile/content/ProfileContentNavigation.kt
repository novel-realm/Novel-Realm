package com.novelrealm.mobile.feature.profile.content

import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.passage.CardSource

/**
 * Where a tab of the profile leads outside the profile. A feature does not import the routes of another, so a tab hands
 * one of these to `ProfileTabNavigation.open`, and the shell turns it into the route of the feature that shows it.
 */
sealed interface ProfileContentNavigation {
    /** A chapter the community names, at the passage or the comment it asks for, which the root resolves. */
    data class Chapter(val chapter: CommunityChapter) : ProfileContentNavigation

    data class Publication(val postId: Long, val revealed: Boolean = false) : ProfileContentNavigation
    data class Edit(val post: SocialPostResponse) : ProfileContentNavigation
    data class Media(val post: SocialPostResponse, val index: Int) : ProfileContentNavigation

    /**
     * The quote cards of the grid full screen, in its order, from the one at [index]; [ownerId] is the owner's, who may
     * share and change them, and null for a visitor. [pseudo] signs the cards that ask for it.
     */
    data class QuoteGallery(val cards: List<CardSource>, val index: Int, val ownerId: Long?, val pseudo: String) :
        ProfileContentNavigation

    /** The Feed composer with the owner's quote card attached, opened by “Publish” in the Forge. */
    data class Compose(val card: DraftCard) : ProfileContentNavigation

    /** “Send in a message” for one of the owner's quotes, in the sheet the root draws over every screen. */
    data class SendTo(val card: MessageShareResponse) : ProfileContentNavigation
}
