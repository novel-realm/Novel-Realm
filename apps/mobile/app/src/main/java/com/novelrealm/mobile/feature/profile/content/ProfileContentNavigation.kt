package com.novelrealm.mobile.feature.profile.content

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.card.shown.ShownCard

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

    /** The quote cards of the grid full screen, in its order, from the one at [index]. */
    data class Cards(val cards: List<ShownCard>, val index: Int) : ProfileContentNavigation

    /** The Feed composer with the owner's quote card attached, opened by “Publish” in the Forge. */
    data class Compose(val card: DraftCard) : ProfileContentNavigation

    data class Share(val card: ShownCard) : ProfileContentNavigation
}
