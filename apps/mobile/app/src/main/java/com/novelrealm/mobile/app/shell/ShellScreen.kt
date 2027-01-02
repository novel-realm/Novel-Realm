// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.app.shell

import androidx.compose.animation.ContentTransform
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import com.novelrealm.mobile.app.navigation.explore.exploreNavigation
import com.novelrealm.mobile.app.navigation.library.libraryNavigation
import com.novelrealm.mobile.app.recents.RecentsLinks
import com.novelrealm.mobile.app.recents.RecentsNavigation
import com.novelrealm.mobile.app.recents.RecentsPageContent
import com.novelrealm.mobile.app.recents.RecentsRoute
import com.novelrealm.mobile.app.recents.RecentsScreen
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.designsystem.hidingheader.rememberNrHidingBarState
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.isTabletLayout
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.backstack.TabStacks
import com.novelrealm.mobile.core.ui.backstack.rememberRouteEntries
import com.novelrealm.mobile.core.ui.backstack.rememberTabStacks
import com.novelrealm.mobile.core.ui.navigation.SceneTransition
import com.novelrealm.mobile.core.ui.navigation.SceneTransitions
import com.novelrealm.mobile.core.ui.navigation.StartedNavDisplay
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.core.ui.navigation.topRoute
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import com.novelrealm.mobile.core.ui.selection.TabSelection
import com.novelrealm.mobile.feature.explore.catalog.ExploreRoute
import com.novelrealm.mobile.feature.explore.catalog.ExploreScreen
import com.novelrealm.mobile.feature.library.overview.LibraryScreen
import com.novelrealm.mobile.feature.profile.overview.ProfileRoute
import com.novelrealm.mobile.feature.profile.overview.ProfileScreen
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** The first screens of the tabs, in the order of the bar; the library's stays at the bottom of the back stack. */
private val TabRoots: List<NavKey> = TopLevelDestination.entries.map { it.route }

@Composable
fun ShellScreen(
    navigation: ShellNavigation,
    motion: NrMotion,
    modifier: Modifier = Modifier,
    viewModel: ShellViewModel = viewModel(factory = ShellViewModel.Factory),
) {
    val stacks = rememberTabStacks(TabRoots)
    var selecting by rememberSaveable { mutableStateOf(false) }
    val top = stacks.shown.top
    val shell by viewModel.uiState.collectAsStateWithLifecycle()

    ShellChecks(stacks.shown, viewModel::onAction)

    val rail = isTabletLayout()
    val overlay = navigation.bubble?.dock?.blocked == true
    val keyboard = !overlay && keyboardOpen()
    // As Mihon's, the rail of a tablet stays beside the content: only the bottom bar of a phone gives way.
    val showNavigation = rail || top.showsTabBar(selecting) && !keyboard
    val selected = selectedTab(top)
    val unread = rememberUpdatedState(shell.unreadCount)
    val bell = rememberUpdatedState(remember(shell.unreadCount, navigation) {
        inboxBell(shell.unreadCount, navigation.onOpen)
    })

    val messages = rememberUpdatedState(shell.messageUnread)
    val requests = remember { TopLevelDestination.entries.associateWith { MutableSharedFlow<Unit>(
        extraBufferCapacity = 1) } }
    val account = AvatarIdentity(shell.accountId, shell.pseudo, shell.avatarUrl)
    val hiding = rememberNrHidingBarState()
    val bar: @Composable () -> Unit = {
        val style = ShellBarStyle(rail = rail, messages = shell.messageUnread > 0, updates = shell.newUpdates,
            extensions = shell.extensionUpdates)

        ShellNavigationBar(selected, account, style) { tab ->
            stacks.selectTab(selected, tab) { requests.getValue(tab).tryEmit(Unit) }
        }
    }

    val tabs = remember(stacks) {
        val selection = TopLevelDestination.entries.associateWith { tab ->
            TabSelection({ selecting = it }) { selectedTab(stacks.shown.top) == tab }
        }

        ShellTabs({ unread.value }, requests::getValue, selection::getValue, { bell.value }, { messages.value },
            hiding)
    }

    val bottomBar: @Composable () -> Unit = { ShellBottomBar({ stacks.shown.top }, hiding, bar) }
    val frame = NrFrame.Tab(keyboardOverlay = overlay, bottomBar = if (showNavigation && !rail) bottomBar else null)
    PlaceEffect(navigation, stacks)

    NrScreen(frame, modifier) { innerPadding ->
        Row(Modifier.fillMaxSize().padding(innerPadding)) {
            if (showNavigation && rail) bar()
            ShellDisplay(stacks, ShellGraphInputs(navigation, tabs, motion))
        }
    }
}

/**
 * The stream of messages is followed while the shell is resumed. The bell's count is asked by the view model once per
 * return to the foreground, never on a switch of tab: a navigation makes no request.
 */
@Composable
private fun ShellChecks(stack: RouteStack, onAction: (ShellAction) -> Unit) {
    val current by rememberUpdatedState(onAction)

    LifecycleResumeEffect(stack) {
        current(ShellAction.Watch)
        onPauseOrDispose { current(ShellAction.Unwatch) }
    }
}

/**
 * The entries are built once per back stack: rebuilding them, at each new [ShellTabs] or [ShellNavigation], would
 * compose every tab again. Its destinations read the current [inputs] when they compose. Back, predictive back
 * included, leaves a tab for the library.
 */
@Composable
private fun RowScope.ShellDisplay(stacks: TabStacks, inputs: ShellGraphInputs) {
    val axis = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val current = rememberUpdatedState(inputs)
    val stack = stacks.shown
    val provider = remember(stacks) {
        entryProvider<NavKey> { tabDestinations(current, stacks) }
    }

    val entries = rememberRouteEntries(stacks.kept, stack.entries, provider)
    val shownKeys = stack.places.map { it.contentKey }
    val shown = remember(entries, shownKeys) { entries.filter { it.contentKey in shownKeys } }
    val move: SceneTransition = {
        val motion = current.value.motion
        val from = initialState.topRoute
        val to = targetState.topRoute

        ContentTransform(motion.shellEnter(from, to, axis), motion.shellExit(from, to, axis), sizeTransform = null)
    }

    StartedNavDisplay(shown, { stack.pop() }, SceneTransitions(move, move), Modifier.weight(1f))
}

private data class ShellGraphInputs(val navigation: ShellNavigation, val tabs: ShellTabs, val motion: NrMotion)

private fun EntryProviderScope<NavKey>.tabDestinations(inputs: State<ShellGraphInputs>, stacks: TabStacks) {
    val stack = stacks.shown
    val open: (Any) -> Unit = { route -> inputs.value.navigation.onOpen(route) }

    screen<LibraryRoute>(stack) { _ ->
        val tabs = inputs.value.tabs

        LibraryScreen(libraryNavigation(open).copy(
            selection = tabs.selection(TopLevelDestination.Library),
            reselect = tabs.topRequest(TopLevelDestination.Library), bell = tabs.bell))
    }

    entry<RecentsRoute> {
        val tabs = inputs.value.tabs

        val links = RecentsLinks(open, tabs.selection(TopLevelDestination.Recents), tabs.bell)

        val shell = inputs.value.navigation
        val asked by shell.place.collectAsStateWithLifecycle()

        RecentsScreen(RecentsNavigation(reselect = tabs.topRequest(TopLevelDestination.Recents), bell = tabs.bell,
            newChapters = asked == ShellPlace.NewChapters.name, onNewChapters = shell.placeShown)) { tab, page ->
            RecentsPageContent(tab, page, links)
        }
    }

    screen<ExploreRoute>(stack) { _ ->
        val tabs = inputs.value.tabs
        val shell = inputs.value.navigation
        val asked by shell.place.collectAsStateWithLifecycle()
        val explore = exploreNavigation(open).copy(bell = tabs.bell,
            extensions = asked == ShellPlace.Extensions.name, onExtensions = shell.placeShown)

        // Mihon's Browse tab opens the global search on a new tap of its tab, rather than going to the top of a list.
        LaunchedEffect(tabs) { tabs.topRequest(TopLevelDestination.Explore).collect { explore.onGlobalSearch() } }
        ExploreScreen(navigation = explore)
    }

    // The tabs' holder lives as long as the shell, so the Fil's entry may keep the one it is built with.
    val feed = inputs.value.tabs
    feedDestinations(open) { routes ->
        routes.copy(bell = feed.bell, unreadMessages = feed.messages, scrollToTop = feed.topRequest(
            TopLevelDestination.Feed), bottomBar = feed.bottomBar, dock = inputs.value.navigation.bubble?.dock)
    }

    entry<ProfileRoute> {
        val tabs = inputs.value.tabs

        ProfileScreen(navigation = profileNavigation(open).copy(scrollToTop = tabs.topRequest(
            TopLevelDestination.Profile), bell = tabs.bell))
    }
}

/**
 * What the shell hands its tabs: the counts, the requests of a new tap on each tab, which Mihon's tabs answer with an
 * action of their own and the Fil and Profil with a return to their top, the link of each tab's selection to the bar,
 * the bell and the unread messages, and the bottom bar the Fil slides away with its list.
 */
private data class ShellTabs(val unread: () -> Long, val topRequest: (TopLevelDestination) -> Flow<Unit>,
    val selection: (TopLevelDestination) -> TabSelection, val bell: () -> NotificationBellSpec?,
    val messages: () -> Long, val bottomBar: NrHidingBarState)

/** Shows the tab of the [ShellPlace] asked for, which turns to the page of that place, if it is one, and answers. */
@Composable
private fun PlaceEffect(navigation: ShellNavigation, stacks: TabStacks) {
    val asked by navigation.place.collectAsStateWithLifecycle()

    SideEffect(asked) {
        val place = ShellPlace.entries.firstOrNull { it.name == asked } ?: return@SideEffect

        stacks.navigateToTab(place.tab)

        if (!place.isPage) navigation.placeShown()
    }
}

/** The bottom bar leaves while the keyboard is up, so a reply bar sits on the keyboard rather than above the bar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun keyboardOpen(): Boolean = WindowInsets.isImeVisible

private fun NavKey.showsTabBar(selecting: Boolean): Boolean = when (this) {
    is LibraryRoute, is RecentsRoute -> !selecting
    else -> true
}
