// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.app.shell

import androidx.annotation.StringRes
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.R
import com.novelrealm.mobile.app.recents.RecentsRoute
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.enter
import com.novelrealm.mobile.core.designsystem.motion.exit
import com.novelrealm.mobile.core.designsystem.motion.tabEnter
import com.novelrealm.mobile.core.designsystem.motion.tabExit
import com.novelrealm.mobile.core.designsystem.navigation.NavigationDestination
import com.novelrealm.mobile.core.designsystem.navigation.NavigationBar
import com.novelrealm.mobile.core.designsystem.navigation.NavigationItems
import com.novelrealm.mobile.core.ui.avatar.AccountTabIcon
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.backstack.TabStacks
import com.novelrealm.mobile.feature.explore.catalog.ExploreRoute
import com.novelrealm.mobile.feature.profile.overview.ProfileRoute
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedRoute

enum class TopLevelDestination(
    val route: NavKey,
    @StringRes val label: Int,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val outline: androidx.compose.ui.graphics.vector.ImageVector,
) {
    Library(LibraryRoute, R.string.common_library_title, Icons.Filled.CollectionsBookmark,
        Icons.Outlined.CollectionsBookmark),
    Recents(RecentsRoute, R.string.common_recents_title, Icons.Filled.History, Icons.Outlined.History),
    Explore(ExploreRoute, R.string.common_explore_title, Icons.Filled.Explore, Icons.Outlined.Explore),
    Feed(FeedRoute, R.string.common_feed_title, Icons.AutoMirrored.Filled.Article, Icons.AutoMirrored.Outlined.Article),
    Profile(ProfileRoute, R.string.common_profile_title, Icons.Filled.Person, Icons.Outlined.Person),
}

/**
 * The bar of the shell as a [rail] beside the content of a tablet, whether [messages] wait unread, the new chapters not
 * seen yet, [updates], which Mihon counts on its Updates tab, and the [extensions] to update, on its Browse tab.
 */
internal data class ShellBarStyle(val rail: Boolean = false, val messages: Boolean = false, val updates: Long = 0L,
    val extensions: Int = 0)

/** The Profil tab shows [account]'s avatar in place of its icons, as Instagram does. */
@Composable
internal fun ShellNavigationBar(selected: TopLevelDestination, account: AvatarIdentity,
    style: ShellBarStyle = ShellBarStyle(), onSelect: (TopLevelDestination) -> Unit) {
    val avatar: @Composable (Boolean) -> Unit = remember(account) { { shown -> AccountTabIcon(account, shown) } }
    val unreadDescription = stringResource(R.string.app_tab_unread_messages_description)
    val destinations: List<NavigationDestination<TopLevelDestination>> = listOf(
        navigationDestination(TopLevelDestination.Library, style, unreadDescription, avatar),
        navigationDestination(TopLevelDestination.Recents, style, unreadDescription, avatar),
        navigationDestination(TopLevelDestination.Explore, style, unreadDescription, avatar),
        navigationDestination(TopLevelDestination.Feed, style, unreadDescription, avatar),
        navigationDestination(TopLevelDestination.Profile, style, unreadDescription, avatar))

    NavigationBar(NavigationItems(destinations, selected, onSelect), rail = style.rail,
        windowInsets = WindowInsets(0))
}

@Composable
private fun navigationDestination(tab: TopLevelDestination, style: ShellBarStyle, unreadDescription: String,
    avatar: @Composable (Boolean) -> Unit): NavigationDestination<TopLevelDestination> {
    val dot = style.messages && tab == TopLevelDestination.Feed
    val count = badgeCount(tab, style)
    val counted = if (tab == TopLevelDestination.Explore) R.plurals.notification_extension_updates_title else
        R.plurals.app_tab_new_chapters_description
    val updates = pluralStringResource(counted, count.toInt(), count.toInt())
    val description = if (dot) unreadDescription else updates.takeIf { count > 0 }

    return NavigationDestination(tab, stringResource(tab.label), tab.outline, tab.icon, count = count,
        badgeDescription = description, dot = dot, picture = avatar.takeIf { tab == TopLevelDestination.Profile })
}

internal enum class TabMove { Switch, ScrollToTop }

internal fun tabMove(current: TopLevelDestination, target: TopLevelDestination): TabMove =
    if (current != target) TabMove.Switch else TabMove.ScrollToTop

internal fun TabStacks.selectTab(current: TopLevelDestination, target: TopLevelDestination, top: () -> Unit) {
    when (tabMove(current, target)) {
        TabMove.Switch -> navigateToTab(target)
        TabMove.ScrollToTop -> top()
    }
}

internal fun TabStacks.navigateToTab(destination: TopLevelDestination) = select(destination.route)

/** The tab whose first screen [route] is, if it is one. */
internal fun tabOf(route: NavKey?): TopLevelDestination? = TopLevelDestination.entries.firstOrNull { it.route == route }

/** The tab the bar shows as current. */
internal fun selectedTab(route: NavKey?): TopLevelDestination = tabOf(route) ?: TopLevelDestination.Library

internal fun tabDirection(from: NavKey?, to: NavKey?): Int {
    val tabs = TopLevelDestination.entries

    return if (tabs.indexOf(tabOf(to)) >= tabs.indexOf(tabOf(from))) 1 else -1
}

/** Whether a move goes from one tab to another, rather than to or from a screen pushed inside a tab. */
internal fun switchesTab(from: TopLevelDestination?, to: TopLevelDestination?): Boolean =
    from != null && to != null && from != to

/** As in Mihon, a switch of tab fades through in place, and a screen pushed inside a tab slides along the axis. */
internal fun NrMotion.shellEnter(from: NavKey?, to: NavKey?, axis: Int): EnterTransition =
    if (switchesTab(tabOf(from), tabOf(to))) tabEnter() else enter(axis * tabDirection(from, to))

internal fun NrMotion.shellExit(from: NavKey?, to: NavKey?, axis: Int): ExitTransition =
    if (switchesTab(tabOf(from), tabOf(to))) tabExit() else exit(axis * tabDirection(from, to))
