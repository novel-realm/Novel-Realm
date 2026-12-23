package com.novelrealm.mobile.app.navigation.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.shell.SHELL_PLACE
import com.novelrealm.mobile.app.shell.ShellPlace
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.lifecycle.Arrival
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgain
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.feature.download.queue.DownloadQueueRoute
import com.novelrealm.mobile.feature.inbox.overview.InboxRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute

/** Set on the entry of the page shown when a notification leads to it, for one that no stream keeps up to date. */
internal const val READ_AGAIN = "read_again"

/** The item the page of an entry is opened for, set again when a notification leads to one of the page shown. */
internal const val ARRIVAL = "arrival"

/**
 * Opens [route], where a notification leads, over the others, unless the screen on top shows that very page already.
 * A chapter or a novel always opens over the one being read, for « Retour » to lead back to it.
 */
internal fun RouteStack.openFromNotification(route: NavKey) {
    if (!top.showsPageOf(route)) return push(route)

    val page = handleOf(routes.lastIndex)

    if (route is PostRoute || route is PublicProfileRoute) page[READ_AGAIN] = true

    route.arrival?.let { page[ARRIVAL] = it }
}

/** Shows [place], a list of a tab, under the screens over the shell, which close. */
internal fun RouteStack.showInShell(place: ShellPlace) {
    handleOf(0)[SHELL_PLACE] = place.name
    popTo(ShellRoute::class)
}

/** What [openFromNotification] asks of the page of this entry. */
@Composable
internal fun EntryNavigator.rememberReadAgain(): ReadAgain = remember(this) {
    ReadAgain(handle.getStateFlow(READ_AGAIN, false)) { handle[READ_AGAIN] = false }
}

/** The item this entry was opened for, [first] when its route names one, or the one a notification asks for since. */
@Composable
internal fun EntryNavigator.rememberArrival(first: Long?): Arrival = remember(this) {
    Arrival(handle.getStateFlow(ARRIVAL, first)) { handle[ARRIVAL] = null }
}

private val NavKey.arrival: Long? get() = when (this) {
    is PostRoute -> replyId
    is ConversationRoute -> messageId
    else -> null
}

/** The same page may have been opened by another route, such as a conversation from the profile of its member. */
private fun NavKey.showsPageOf(target: NavKey): Boolean = when (this) {
    InboxRoute, DownloadQueueRoute, is MailboxRoute -> target == this
    is PostRoute -> target is PostRoute && target.postId == postId
    is PublicProfileRoute -> target is PublicProfileRoute && target.userId == userId && !preview
    is ConversationRoute -> target is ConversationRoute &&
        (same(target.conversationId, conversationId) || same(target.memberId, memberId))

    else -> false
}

private fun same(one: Long, other: Long): Boolean = one > 0 && one == other
