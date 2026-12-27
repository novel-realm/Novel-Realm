package com.novelrealm.mobile.app.navigation.profile

import com.novelrealm.mobile.feature.profile.content.ProfileContentNavigation
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryRoute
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
    is ProfileContentNavigation.Media -> GalleryRoute.post(target.post, target.index) ?: PostRoute(target.post.id)
    is ProfileContentNavigation.QuoteGallery ->
        GalleryRoute.cards(target.cards, target.index, target.ownerId, target.pseudo)
    is ProfileContentNavigation.Compose -> BubbleNavigation.Card(target.card)
    else -> target
}
