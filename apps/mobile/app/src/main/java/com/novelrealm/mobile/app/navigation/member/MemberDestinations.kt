package com.novelrealm.mobile.app.navigation.member

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.export.exporting
import com.novelrealm.mobile.app.navigation.book.openBook
import com.novelrealm.mobile.app.navigation.inbox.rememberArrival
import com.novelrealm.mobile.app.navigation.inbox.rememberReadAgain
import com.novelrealm.mobile.app.reaction.ReactionPalettePanel
import com.novelrealm.mobile.app.sendto.Sending
import com.novelrealm.mobile.app.sendto.openOrSend
import com.novelrealm.mobile.app.shell.feedNavigation
import com.novelrealm.mobile.app.shell.profileNavigation
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.core.ui.report.reporting
import com.novelrealm.mobile.feature.member.lists.MemberListsNavigation
import com.novelrealm.mobile.feature.member.lists.MemberListsRoute
import com.novelrealm.mobile.feature.member.lists.MemberListsScreen
import com.novelrealm.mobile.feature.member.search.ReaderSearchNavigation
import com.novelrealm.mobile.feature.member.search.ReaderSearchRoute
import com.novelrealm.mobile.feature.member.search.ReaderSearchScreen
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.profile.shelf.SharedShelfNavigation
import com.novelrealm.mobile.feature.profile.shelf.SharedShelfRoute
import com.novelrealm.mobile.feature.profile.shelf.SharedShelfScreen
import com.novelrealm.mobile.feature.profile.showcase.ShowcaseNavigation
import com.novelrealm.mobile.feature.profile.showcase.ShowcaseRoute
import com.novelrealm.mobile.feature.profile.showcase.ShowcaseScreen
import com.novelrealm.mobile.feature.profile.visit.PublicProfileNavigation
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileScreen
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.post.PostNavigation
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostScreen

internal fun EntryProviderScope<NavKey>.memberDestinations(stack: RouteStack, sending: () -> Sending,
    books: (CommunityBook) -> Unit, compose: (BubbleNavigation.Entry) -> Unit) {
    screen<PostRoute>(stack) { nav ->
        val open: (Any) -> Unit = { nav.openOrSend(it, sending(), books, compose) }
        val feed = feedNavigation(open) { open(it) }.exporting()
        val route = nav.route<PostRoute>()

        ReactionPalettePanel { palette ->
            PostScreen(route, PostNavigation(feed, nav.back, nav.rememberReadAgain(),
                nav.rememberArrival(route.replyId), palette))
        }
    }

    screen<PublicProfileRoute>(stack) { nav ->
        val navigation = profileNavigation({ nav.openOrSend(it, sending(), books, compose) }, nav.back)
            .copy(readAgain = nav.rememberReadAgain())

        PublicProfileScreen(PublicProfileNavigation(navigation))
    }

    screen<ReaderSearchRoute>(stack) { nav ->
        ReaderSearchScreen(ReaderSearchNavigation(nav.back, { id -> nav.navigate(PublicProfileRoute(id)) },
            { id -> nav.navigate(ConversationRoute(memberId = id)) }, reporting()::member))
    }

    screen<MemberListsRoute>(stack) { nav ->
        MemberListsScreen(nav.route(), MemberListsNavigation(nav.back,
            { nav.navigate(PublicProfileRoute(it)) }, { nav.navigate(ConversationRoute(memberId = it)) },
            reporting()::member, { nav.openOrSend(it, sending(), books, compose) },
            { nav.navigate(ReaderSearchRoute()) }))
    }

    screen<ShowcaseRoute>(stack) { nav -> ShowcaseScreen(ShowcaseNavigation(nav.back)) }
    screen<SharedShelfRoute>(stack) { nav ->
        SharedShelfScreen(nav.route(), SharedShelfNavigation(nav.back) { nav.openBook(it, books) })
    }
}
