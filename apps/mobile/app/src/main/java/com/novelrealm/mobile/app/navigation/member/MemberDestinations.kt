package com.novelrealm.mobile.app.navigation.member

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.cardprinter.printingCards
import com.novelrealm.mobile.app.navigation.book.openBook
import com.novelrealm.mobile.app.sendto.openOrSend
import com.novelrealm.mobile.app.shell.feedNavigation
import com.novelrealm.mobile.app.shell.profileNavigation
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.feature.member.lists.MemberListsNavigation
import com.novelrealm.mobile.feature.member.lists.MemberListsRoute
import com.novelrealm.mobile.feature.member.lists.MemberListsScreen
import com.novelrealm.mobile.feature.member.search.ReaderSearchNavigation
import com.novelrealm.mobile.feature.member.search.ReaderSearchRoute
import com.novelrealm.mobile.feature.member.search.ReaderSearchScreen
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.profile.report.ReportMemberNavigation
import com.novelrealm.mobile.feature.profile.report.ReportMemberRoute
import com.novelrealm.mobile.feature.profile.report.ReportMemberScreen
import com.novelrealm.mobile.feature.profile.shelf.SharedShelfNavigation
import com.novelrealm.mobile.feature.profile.shelf.SharedShelfRoute
import com.novelrealm.mobile.feature.profile.shelf.SharedShelfScreen
import com.novelrealm.mobile.feature.profile.showcase.ShowcaseNavigation
import com.novelrealm.mobile.feature.profile.showcase.ShowcaseRoute
import com.novelrealm.mobile.feature.profile.showcase.ShowcaseScreen
import com.novelrealm.mobile.feature.profile.visit.PublicProfileNavigation
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileScreen
import com.novelrealm.mobile.feature.socialfeed.post.PostNavigation
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostScreen

internal fun EntryProviderScope<NavKey>.memberDestinations(stack: RouteStack, send: (SendItem) -> Unit,
    books: (CommunityBook) -> Unit) {
    screen<PostRoute>(stack) { nav ->
        val open: (Any) -> Unit = { nav.openOrSend(it, send, books) }
        val feed = feedNavigation(open) { open(it) }.printingCards()
        PostScreen(nav.route(), PostNavigation(feed, nav.back))
    }

    screen<PublicProfileRoute>(stack) { nav ->
        MemberReportPanel { report ->
            val navigation = profileNavigation({ destination ->
                if (destination is ReportMemberRoute) report(destination.userId, destination.pseudo)
                else nav.openOrSend(destination, send, books)
            }, nav.back)

            PublicProfileScreen(PublicProfileNavigation(navigation))
        }
    }

    screen<ReaderSearchRoute>(stack) { nav ->
        MemberReportPanel { report ->
            ReaderSearchScreen(ReaderSearchNavigation(nav.back, { id -> nav.navigate(PublicProfileRoute(id)) },
                { id -> nav.navigate(ConversationRoute(memberId = id)) }, report))
        }
    }

    screen<MemberListsRoute>(stack) { nav ->
        MemberReportPanel { report ->
            MemberListsScreen(nav.route(), MemberListsNavigation(nav.back,
                { nav.navigate(PublicProfileRoute(it)) }, { nav.navigate(ConversationRoute(memberId = it)) },
                report, { nav.openOrSend(it, send, books) }, { nav.navigate(ReaderSearchRoute()) }))
        }
    }

    screen<ShowcaseRoute>(stack) { nav -> ShowcaseScreen(ShowcaseNavigation(nav.back)) }
    screen<SharedShelfRoute>(stack) { nav ->
        SharedShelfScreen(nav.route(), SharedShelfNavigation(nav.back) { nav.openBook(it, books) })
    }

    screen<ReportMemberRoute>(stack) { nav ->
        ReportMemberScreen(nav.route(), ReportMemberNavigation(nav.back))
    }
}

/** Keep the originating screen in place while the report and its optional safety actions share one sheet. */
@Composable
private fun MemberReportPanel(content: @Composable ((Long, String) -> Unit) -> Unit) {
    var memberId by rememberSaveable { mutableStateOf<Long?>(null) }
    var name by rememberSaveable { mutableStateOf("") }

    content { id, pseudo ->
        memberId = id
        name = pseudo
    }

    memberId?.let { id ->
        ReportMemberScreen(ReportMemberRoute(id, name), ReportMemberNavigation { memberId = null })
    }
}
