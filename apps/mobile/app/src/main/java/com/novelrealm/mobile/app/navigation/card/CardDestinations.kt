package com.novelrealm.mobile.app.navigation.card

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.app.navigation.book.openBook
import com.novelrealm.mobile.app.sendto.Sending
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.card.CardNavigation
import com.novelrealm.mobile.feature.card.CardRoute
import com.novelrealm.mobile.feature.card.CardScreen
import com.novelrealm.mobile.feature.forge.editor.ForgeRoute
import com.novelrealm.mobile.feature.gallery.viewer.GalleryRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute

/** Where the entry of a card keeps the page it shows. */
internal const val CARD_PAGE = "cardPage"

/** The card in full, which every place that shows one opens. */
internal fun EntryProviderScope<NavKey>.cardDestinations(stack: RouteStack, sending: () -> Sending,
    books: (CommunityBook) -> Unit) = screen<CardRoute>(stack) { nav ->
    CardScreen(CardNavigation(
        onBack = nav.back,
        onOpenNovel = { nav.openBook(it, books) },
        onCustomize = { nav.navigate(ForgeRoute.from(it)) },
        onShare = { nav.move { sending().share(it) } },
        onMember = { nav.navigate(PublicProfileRoute(it)) },
        onPage = { nav.handle[CARD_PAGE] = it },
        covered = { nav.key != stack.top && nav.key in stack.routes },
    ))
}

/** What a touch on the picture of a post opens: the card of a quote, else its own pictures. */
internal fun mediaRoute(post: SocialPostResponse, index: Int): NavKey? =
    ShownCard.of(post)?.let { CardRoute.of(listOf(it)) } ?: GalleryRoute.post(post, index)
