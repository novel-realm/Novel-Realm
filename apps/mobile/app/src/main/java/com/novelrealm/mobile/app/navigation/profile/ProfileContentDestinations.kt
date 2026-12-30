package com.novelrealm.mobile.app.navigation.profile

import com.novelrealm.mobile.app.navigation.card.mediaRoute
import com.novelrealm.mobile.feature.card.CardRoute
import com.novelrealm.mobile.feature.profile.content.ProfileContentNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute

/**
 * The route a tab of the profile asks for through `ProfileTabNavigation.open`: a [ProfileContentNavigation] becomes the
 * route of the feature that shows it, or the book of the community the root resolves, and a route passes as it is.
 */
internal fun profileContentRoute(target: Any): Any = when (target) {
    is ProfileContentNavigation.Chapter -> target.chapter
    is ProfileContentNavigation.Publication -> PostRoute(target.postId, target.revealed)
    is ProfileContentNavigation.Edit -> BubbleNavigation.Edit(target.post)
    is ProfileContentNavigation.Media -> mediaRoute(target.post, target.index) ?: PostRoute(target.post.id)
    is ProfileContentNavigation.Cards -> CardRoute.of(target.cards, target.index)
    is ProfileContentNavigation.Share -> target.card
    is ProfileContentNavigation.Compose -> BubbleNavigation.Card(target.card)
    else -> target
}
