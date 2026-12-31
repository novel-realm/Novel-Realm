package com.novelrealm.mobile.app.sendto

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import com.novelrealm.mobile.R
import com.novelrealm.mobile.app.export.postExport
import com.novelrealm.mobile.app.navigation.book.openBook
import com.novelrealm.mobile.app.navigation.messages.messageCards
import com.novelrealm.mobile.app.notice.rootNoticePlace
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.core.ui.navigation.asRoute
import com.novelrealm.mobile.core.ui.sendto.QuoteShareActions
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.data.sendto.SendStart
import com.novelrealm.mobile.core.data.sendto.SendToForm
import com.novelrealm.mobile.core.ui.sendto.launchShare
import com.novelrealm.mobile.feature.messages.sendto.SendToNavigation
import com.novelrealm.mobile.feature.messages.sendto.SendToScreen
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val COVER_WAIT = 1_000L

/**
 * A tab of a profile and a post of the Fil ask for the sheet of an item to send, or of a card to share, as they ask for
 * a route, and for a book of the community, which [books] resolves on the phone's database.
 */
internal fun EntryNavigator.openOrSend(target: Any, sending: Sending, books: (CommunityBook) -> Unit,
    compose: (BubbleNavigation.Entry) -> Unit) =
    when (target) {
        is ShownCard -> sending.share(target)
        is BubbleNavigation.Entry -> compose(target)
        is SendItem -> sending.send(target)
        is CommunityBook -> openBook(target, books)
        else -> navigate(target)
    }

/**
 * « Envoyer en message » over every route, so that its snackbar stays once the sheet closed and the screen that asked
 * for it changed; over the tabs, the snackbar rises above their bar.
 */
@Composable
internal fun BoxScope.SendToLayer(sending: Sending, stack: RouteStack, host: BubbleNavigation.Host,
    notify: (String) -> Unit) {
    val request = sending.request
    val cards = messageCards { route ->
        sending.close()
        stack.push(route)
    }

    val post = (request?.start as? SendStart.Destinations)?.postId
    val quote = request?.quote()
    val feed: () -> Unit = {
        if (post != null) stack.push(PostRoute(post))
        else quote?.let { host.open(BubbleNavigation.Card(it)) }
    }

    val share = QuoteShareActions(sending::choose, feed.takeIf { post != null || quote != null },
        other = { request?.let(sending::export) }, published = post != null)

    val navigation = SendToNavigation(cards, share, sending::close) { route -> stack.push(route.asRoute()) }

    SendToScreen(sending.form(stack), navigation, rootNoticePlace(stack, host.dock.notices))

    ShareCardEffect(sending, stack, notify)
}

@Composable
private fun Sending.form(stack: RouteStack): SendToForm? {
    val active = request ?: return null
    val pages = stack.places
    val origin = rememberSaveable(active) { pages.last().contentKey }

    if (pages.none { it.contentKey == origin }) SideEffect { close() }

    return SendToForm(active, covered = pages.last().contentKey != origin)
}

@Composable
private fun ShareCardEffect(sending: Sending, stack: RouteStack, notify: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val card = sending.printing ?: return
    val export = postExport().cards
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val report by rememberUpdatedState(notify)
    val failure by rememberUpdatedState(stringResource(R.string.ui_card_share_failed_message))

    LaunchedEffect(card) {
        val origin = stack.top
        val intent = export.share(card)

        lifecycle.withResumed {
            if (!sending.finish(card)) return@withResumed

            if (origin != stack.top) sending.close()
            else if (intent == null) {
                sending.close()
                report(failure)
            } else {
                context.launchShare(intent)
                scope.launch { sending.closeOnceCovered(lifecycle) }
            }
        }
    }
}

/** Waits for the other app to come over this one, or for the time it should have taken. */
private suspend fun Sending.closeOnceCovered(lifecycle: Lifecycle) {
    withTimeoutOrNull(COVER_WAIT) { lifecycle.currentStateFlow.first { !it.isAtLeast(Lifecycle.State.RESUMED) } }
    close()
}
