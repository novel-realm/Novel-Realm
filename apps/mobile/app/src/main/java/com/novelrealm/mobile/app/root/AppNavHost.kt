package com.novelrealm.mobile.app.root

import androidx.compose.animation.ContentTransform
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.scene.Scene
import com.novelrealm.mobile.R
import com.novelrealm.mobile.app.attachment.rememberAttachmentPanel
import com.novelrealm.mobile.app.navigation.book.BookOpenerPanel
import com.novelrealm.mobile.app.navigation.book.BookTap
import com.novelrealm.mobile.app.navigation.book.rememberBookTap
import com.novelrealm.mobile.app.navigation.card.DeletedCardsPanel
import com.novelrealm.mobile.app.navigation.card.cardDestinations
import com.novelrealm.mobile.app.navigation.explore.exploreDestinations
import com.novelrealm.mobile.app.navigation.explore.migrationDestinations
import com.novelrealm.mobile.app.navigation.explore.offerRepository
import com.novelrealm.mobile.app.navigation.inbox.destinationOf
import com.novelrealm.mobile.app.navigation.inbox.inboxDestinations
import com.novelrealm.mobile.app.navigation.inbox.openFromNotification
import com.novelrealm.mobile.app.navigation.inbox.showInShell
import com.novelrealm.mobile.app.navigation.library.libraryDestinations
import com.novelrealm.mobile.app.navigation.member.memberDestinations
import com.novelrealm.mobile.app.navigation.messages.messageDestinations
import com.novelrealm.mobile.app.navigation.novel.novelDestinations
import com.novelrealm.mobile.app.navigation.reader.ReaderInputs
import com.novelrealm.mobile.app.navigation.reader.readerDestinations
import com.novelrealm.mobile.app.navigation.settings.preferenceDestinations
import com.novelrealm.mobile.app.navigation.webview.webViewDestinations
import com.novelrealm.mobile.app.notice.RootNoticeLayer
import com.novelrealm.mobile.app.notice.rememberRootNotice
import com.novelrealm.mobile.app.sendto.SendToLayer
import com.novelrealm.mobile.app.sendto.Sending
import com.novelrealm.mobile.app.sendto.openOrSend
import com.novelrealm.mobile.app.sendto.rememberSending
import com.novelrealm.mobile.app.shell.SHELL_PLACE
import com.novelrealm.mobile.app.shell.ShellNavigation
import com.novelrealm.mobile.app.shell.ShellPlace
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.app.shell.ShellScreen
import com.novelrealm.mobile.app.statebanner.AppStatePanel
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.data.composer.DraftReview
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.enter
import com.novelrealm.mobile.core.designsystem.motion.exit
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.backstack.rememberRouteEntries
import com.novelrealm.mobile.core.ui.backstack.rememberRouteStack
import com.novelrealm.mobile.core.ui.card.flight.cardBack
import com.novelrealm.mobile.core.ui.card.flight.cardOver
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.core.ui.navigation.RetainedDisplay
import com.novelrealm.mobile.core.ui.navigation.SceneTransitions
import com.novelrealm.mobile.core.ui.navigation.asRoute
import com.novelrealm.mobile.core.ui.navigation.retainedScreen
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.core.ui.navigation.topRoute
import com.novelrealm.mobile.feature.account.security.AccountNavigation
import com.novelrealm.mobile.feature.account.security.AccountRoute
import com.novelrealm.mobile.feature.account.security.AccountScreen
import com.novelrealm.mobile.feature.appearance.language.AppLanguageNavigation
import com.novelrealm.mobile.feature.appearance.language.AppLanguageRoute
import com.novelrealm.mobile.feature.appearance.language.AppLanguageScreen
import com.novelrealm.mobile.feature.appearance.theme.AppearanceNavigation
import com.novelrealm.mobile.feature.appearance.theme.AppearanceRoute
import com.novelrealm.mobile.feature.appearance.theme.AppearanceScreen
import com.novelrealm.mobile.feature.card.CardRoute
import com.novelrealm.mobile.feature.forge.editor.ForgeNavigation
import com.novelrealm.mobile.feature.forge.editor.ForgeRoute
import com.novelrealm.mobile.feature.forge.editor.ForgeScreen
import com.novelrealm.mobile.feature.gallery.viewer.GalleryNavigation
import com.novelrealm.mobile.feature.gallery.viewer.GalleryRoute
import com.novelrealm.mobile.feature.gallery.viewer.GalleryScreen
import com.novelrealm.mobile.feature.profile.customize.CustomizeNavigation
import com.novelrealm.mobile.feature.profile.edit.EditProfileNavigation
import com.novelrealm.mobile.feature.profile.edit.EditProfileRoute
import com.novelrealm.mobile.feature.profile.edit.EditProfileScreen
import com.novelrealm.mobile.feature.profile.pinning.PinnedQuoteNavigation
import com.novelrealm.mobile.feature.profile.pinning.PinnedQuoteRoute
import com.novelrealm.mobile.feature.profile.pinning.PinnedQuoteScreen
import com.novelrealm.mobile.feature.profile.showcase.ShowcaseRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsNavigation
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsRoute
import com.novelrealm.mobile.feature.reader.settings.ReaderSettingsScreen
import com.novelrealm.mobile.feature.review.overview.ReviewsNavigation
import com.novelrealm.mobile.feature.review.overview.ReviewsRoute
import com.novelrealm.mobile.feature.review.overview.ReviewsScreen
import com.novelrealm.mobile.feature.settings.privacy.SharedShelvesRoute
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleScreen
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute

@Composable
internal fun AppNavHost(navigation: RootNavigation, appearance: NrAppearance, modifier: Modifier = Modifier) {
    val stack = rememberRouteStack(ShellRoute)
    val notice = rememberRootNotice()
    val tap = rememberBookTap()
    val books: (CommunityBook) -> Unit = remember(tap) { { tap.value = BookTap(it) } }

    val sending = rememberSending()
    val attachments = rememberAttachmentPanel()
    val bubble = BubbleNavigation(attachments,
        { stack.pushSingleTop(PublicProfileRoute(it)) }) {
        if (stack.top !is ReaderRoute) stack.showInShell(ShellPlace.Feed)
    }

    if (sending.quoteId != null || stack.routes.any { it is ForgeRoute || it is CardRoute }) {
        stack.DeletedCardsPanel(sending)
    }

    Box(modifier.fillMaxSize()) {
        BubbleScreen(bubble, stack.routes.lastIndex) { host ->
            stack.ExternalNavigation(navigation, host, books) { notice.value = it }

            val inputs = RootInputs(navigation.onLogout, appearance, sending, books, navigation.openNotice, host,
                attachments)

            stack.AppBarsEffect(appearance.dark)
            AppStatePanel(immersive = stack.top.immersive) { RootDisplay(stack, inputs) }
            SendToLayer(sending, stack, host) { notice.value = it }
            RootNoticeLayer(notice.value, stack, host.dock.notices) { notice.value = null }
        }

        BookOpenerPanel(tap.value, stack, notify = { notice.value = it })
    }
}

@Composable
internal fun RouteStack.ExternalNavigation(navigation: RootNavigation, host: BubbleNavigation.Host,
    books: (CommunityBook) -> Unit, notify: (String) -> Unit) {
    val pendingTarget = navigation.pendingTarget
    SideEffect(navigation.appLink) {
        val link = navigation.appLink ?: return@SideEffect
        val repository = offeredRepository(link)
        val route = socialDestination(link)?.asRoute()

        when {
            repository != null -> offerRepository(repository, covered = host.dock.blocked)
            route == null -> Unit
            host.dock.blocked -> push(route)
            else -> pushSingleTop(route)
        }

        navigation.consumeLink()
    }

    val missing = stringResource(R.string.inbox_overview_content_unavailable_message)
    val failure = pendingTarget?.failure?.toUiText()?.resolve()

    SideEffect(pendingTarget) {
        if (pendingTarget == null) return@SideEffect

        val route = destinationOf(pendingTarget)

        when {
            failure != null -> notify(failure)
            route == null -> notify(missing)
            route is ShellPlace -> {
                host.dismiss()
                showInShell(route)
            }
            route is CommunityBook -> books(route)
            host.dock.blocked -> push(route.asRoute())
            else -> openFromNotification(route.asRoute())
        }

        navigation.onOpenTarget(pendingTarget)
    }
}

/**
 * What the root's destinations read when they compose; they are built once per back stack. [books] opens a book of
 * the community.
 */
private data class RootInputs(val onLogout: () -> Unit, override val appearance: NrAppearance,
    override val sending: Sending,
    val books: (CommunityBook) -> Unit,
    val openNotice: (PushTarget) -> Unit, val bubble: BubbleNavigation.Host,
    override val attachments: AttachmentPanel) : ReaderInputs

/** Whether a screen fills the phone with a ground of its own, on which the strips of the app's states draw nothing. */
private val NavKey.immersive: Boolean
    get() = this is ReaderRoute || this is ForgeRoute || this is CardRoute || this is GalleryRoute

/** The root's back stack: a screen opens over the previous one, which slides away, and back slides it in again. */
@Composable
private fun RootDisplay(stack: RouteStack, inputs: RootInputs) {
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    val current = rememberUpdatedState(inputs)
    val provider = remember(stack) { entryProvider<NavKey> { rootDestinations(stack, current) } }
    val entries = rememberRouteEntries(stack.places, stack.entries, provider)
    val transitions = remember(direction) {
        val motion = { current.value.appearance.motion }

        SceneTransitions(push = { if (targetState.isCard) motion().cardOver() else motion().slide(direction) },
            pop = { if (initialState.isCard) cardBack() else motion().slide(-direction) })
    }

    RetainedDisplay(entries, onBack = { stack.pop() }, transitions = transitions)
}

private val Scene<NavKey>.isCard: Boolean get() = topRoute is CardRoute

/** A screen comes in from the side of [direction] and pushes the one it covers to the other side. */
private fun NrMotion.slide(direction: Int) = ContentTransform(enter(direction), exit(direction), sizeTransform = null)

private fun EntryProviderScope<NavKey>.rootDestinations(stack: RouteStack, inputs: State<RootInputs>) {
    val onLogout = { inputs.value.onLogout() }
    val books: (CommunityBook) -> Unit = { inputs.value.books(it) }

    retainedScreen<ShellRoute>(stack) { nav -> ShellEntry(nav, inputs.value) }

    preferenceDestinations(stack, onLogout)
    settingsDestinations(stack, onLogout, inputs)
    memberDestinations(stack, { inputs.value.sending }, books, inputs.value.bubble.open)
    contentDestinations(stack, inputs.value.bubble.open)
    messageDestinations(stack, books, inputs.value.attachments)
    exploreDestinations(stack)
    migrationDestinations(stack)
    webViewDestinations(stack)
    cardDestinations(stack, { inputs.value.sending }, books)
    readerDestinations(stack, inputs, books)
    libraryDestinations(stack)
}

/** The tab shell, whose navigation is kept as long as its entry, so that its back stacks are never built again. */
@Composable
private fun ShellEntry(nav: EntryNavigator, inputs: RootInputs) {
    val navigation = remember(nav) {
        ShellNavigation(onOpen = { nav.openOrSend(it, inputs.sending, inputs.books, inputs.bubble.open) },
            bubble = inputs.bubble,
            place = nav.handle.getStateFlow(SHELL_PLACE, null),
            placeShown = { nav.handle[SHELL_PLACE] = null })
    }

    ShellScreen(motion = inputs.appearance.motion, navigation = navigation)
}

private fun EntryProviderScope<NavKey>.settingsDestinations(stack: RouteStack, onLogout: () -> Unit,
    inputs: State<RootInputs>) {
    screen<EditProfileRoute>(stack) { nav ->
        EditProfileScreen(navigation = EditProfileNavigation(nav.back, CustomizeNavigation(
            onShowcase = { memberId -> nav.navigate(ShowcaseRoute(memberId)) },
            onPinned = { nav.navigate(PinnedQuoteRoute) },
            onShelves = { enable -> nav.navigate(SharedShelvesRoute(enable)) },
            onPreview = { memberId -> nav.navigate(PublicProfileRoute(memberId, preview = true)) },
        )))
    }

    screen<PinnedQuoteRoute>(stack) { nav -> PinnedQuoteScreen(PinnedQuoteNavigation(nav.back)) }
    // The account no longer exists: the session is closed already, and the root switches to the sign-in on its own.
    screen<AccountRoute>(stack) { nav ->
        AccountScreen(navigation = AccountNavigation(onBack = nav.back, onAccountDeleted = nav.back,
            onLogout = onLogout, onEditProfile = { nav.navigate(EditProfileRoute) }))
    }

    screen<AppearanceRoute>(stack) { nav ->
        AppearanceScreen(AppearanceNavigation(nav.back) { nav.navigate(AppLanguageRoute) },
            appearance = inputs.value.appearance)
    }

    screen<AppLanguageRoute>(stack) { nav -> AppLanguageScreen(AppLanguageNavigation(nav.back)) }

    screen<ReaderSettingsRoute>(stack) { nav -> ReaderSettingsScreen(ReaderSettingsNavigation(nav.back)) }
    screen<ForgeRoute>(stack, over = { it.opensOver }) { nav ->
        ForgeScreen(ForgeNavigation(nav.back, { nav.move { inputs.value.sending.share(it) } },
            grows = nav.route<ForgeRoute>().grows))
    }

    screen<GalleryRoute>(stack) { nav ->
        GalleryScreen(GalleryNavigation(nav.back) { novel ->
            nav.move {
                pop()
                inputs.value.books(novel)
            }
        })
    }

    inboxDestinations(stack) { inputs.value.openNotice(it) }
}

/**
 * The novel and its reviews. The reader is declared beside the root destinations, because it needs the appearance and
 * the share sheet.
 */
private fun EntryProviderScope<NavKey>.contentDestinations(stack: RouteStack,
    compose: (BubbleNavigation.Entry) -> Unit) {
    novelDestinations(stack)

    screen<ReviewsRoute>(stack) { nav ->
        val route = nav.route<ReviewsRoute>()

        ReviewsScreen(ReviewsNavigation(nav.back, openPost = { nav.navigate(PostRoute(it)) },
            openMember = { nav.navigate(PublicProfileRoute(it)) }, share = { saved, author ->
                val review = DraftReview(route.novelId, saved.rating, saved.body, route.novelTitle, route.novelCover,
                    author)

                compose(BubbleNavigation.Review(saved.id, review))
            }))
    }
}

internal data class RootNavigation(val onLogout: () -> Unit, val pendingTarget: PushTarget?,
    val openNotice: (PushTarget) -> Unit = {}, val onOpenTarget: (PushTarget) -> Unit,
    val appLink: String? = null, val consumeLink: () -> Unit = {})
