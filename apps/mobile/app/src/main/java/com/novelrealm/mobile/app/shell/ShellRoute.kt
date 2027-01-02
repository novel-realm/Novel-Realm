package com.novelrealm.mobile.app.shell

import androidx.compose.runtime.Composable
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.export.exporting
import com.novelrealm.mobile.app.navigation.card.mediaRoute
import com.novelrealm.mobile.app.navigation.profile.profileContentRoute
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBar
import com.novelrealm.mobile.core.designsystem.hidingheader.NrHidingBarState
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.inbox.overview.InboxRoute
import com.novelrealm.mobile.feature.library.category.CategoryRoute
import com.novelrealm.mobile.feature.member.lists.MemberListsRoute
import com.novelrealm.mobile.feature.member.search.ReaderSearchRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.profile.edit.EditProfileRoute
import com.novelrealm.mobile.feature.profile.overview.ProfileNavigation
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.settings.more.MoreRoute
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedNavigation
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedRoute
import com.novelrealm.mobile.feature.socialfeed.timeline.FeedScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

@Serializable
data object ShellRoute : NavKey

/** The first screen of the Library tab, Mihon's library on the phone's database. */
@Serializable
data object LibraryRoute : NavKey

/**
 * [onOpen] opens a route of the root navigation full screen over the shell, such as a novel or the inbox.
 * [place] names the [ShellPlace] a notification or a screen over the shell asks for, and [placeShown] answers it once
 * it is shown.
 */
data class ShellNavigation(
    val onOpen: (route: Any) -> Unit,
    val place: StateFlow<String?> = MutableStateFlow(null),
    val placeShown: () -> Unit = {},
    val bubble: BubbleNavigation.Host? = null,
)

/**
 * A list of a tab the shell is asked for: the Fil once a post is published from any screen, the new chapters or the
 * extensions. A tab with several pages turns to the one of the place, then answers itself.
 */
internal enum class ShellPlace(val tab: TopLevelDestination, val isPage: Boolean = true) {
    Feed(TopLevelDestination.Feed, isPage = false),
    NewChapters(TopLevelDestination.Recents),
    Extensions(TopLevelDestination.Explore),
}

/** The key of the shell's entry that asks it for a [ShellPlace], by its name. */
internal const val SHELL_PLACE = "shell_place"

internal fun feedNavigation(open: (Any) -> Unit, post: (PostRoute) -> Unit) = FeedNavigation(
    readers = { open(ReaderSearchRoute()) },
    messages = { open(MailboxRoute()) },
    member = { open(PublicProfileRoute(it)) },
    novel = open,
    post = post,
    media = { publication, index -> mediaRoute(publication, index)?.let(open) },
    localNovel = { open(NovelRoute(it, fromSource = false)) },
    migrate = { from, to -> open(MigrateDialogRoute(from, to)) },
    editCategories = { open(CategoryRoute) },
    correct = { open(BubbleNavigation.Outbox(it)) },
    editPost = { open(BubbleNavigation.Edit(it)) },
    send = { open(SendItem.post(it)) },
    shareCard = open,
    message = { open(ConversationRoute(memberId = it)) },
)

internal fun profileNavigation(open: (Any) -> Unit, back: (() -> Unit)? = null) = ProfileNavigation(
    onOpen = { open(profileContentRoute(it)) },
    onReaders = { open(MemberListsRoute(it.memberId, it.pseudo, it.tab, it.owner, known = it.known)) },
    onFindReaders = { open(ReaderSearchRoute()) },
    onSettings = { open(MoreRoute) },
    onMessage = { open(ConversationRoute(memberId = it)) },
    onConversation = { open(ConversationRoute(conversationId = it)) },
    onCustomize = { open(EditProfileRoute) },
    onPreview = { open(PublicProfileRoute(it, preview = true)) },
    onNovel = open,
    onBack = back,
)

/** The bell every tab's bar shows: its badge counts [unread], and a tap opens the inbox over the shell. */
internal fun inboxBell(unread: Long, open: (Any) -> Unit) = NotificationBellSpec(unread) { open(InboxRoute) }

/**
 * The Fil's tab. A post opens through [open], full screen over the shell like a novel, so that its page has no bottom
 * bar and the bar comes back with the Fil as it was, with no change of height under either screen. [shell] adds what
 * the shell lends it: its bell, the count of unread conversations, the requests to go to the top and its bottom bar.
 */
internal fun EntryProviderScope<NavKey>.feedDestinations(open: (Any) -> Unit,
    shell: (FeedNavigation) -> FeedNavigation) {
    val routes = shell(feedNavigation(open, open))

    entry<FeedRoute> { FeedScreen(routes.exporting()) }
}

/** How far the bar has left under the screen [top]: only the Fil's slides away with its list, as X's does. */
internal fun barHidden(top: NavKey, hidden: Float): Float = if (top == FeedRoute) hidden else 0f

/** The bottom bar of the shell, which slides away with the Fil's header while the Fil is the screen shown. */
@Composable
internal fun ShellBottomBar(top: () -> NavKey, hiding: NrHidingBarState, bar: @Composable () -> Unit) {
    NrHidingBar({ barHidden(top(), hiding.hidden) }, content = bar)
}
