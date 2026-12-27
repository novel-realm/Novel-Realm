package com.novelrealm.mobile.app.sendto

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import com.novelrealm.mobile.app.cardprinter.messageCards
import com.novelrealm.mobile.app.navigation.book.openBook
import com.novelrealm.mobile.app.notice.rootNoticePlace
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeTop
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.core.ui.navigation.asRoute
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.feature.messages.sendto.SendToNavigation
import com.novelrealm.mobile.feature.messages.sendto.SendToScreen
import com.novelrealm.mobile.feature.profile.content.ProfileContentNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation

internal val SendItemSaver = Saver<SendItem?, String>(
    save = { item -> item?.let { bookRefJson.encodeToString<SendItem>(it) } },
    restore = { bookRefJson.decodeFromString<SendItem>(it) },
)

/** The item a screen asked to send, kept while the sheet is up, across a rotation too. */
@Composable
internal fun rememberSending(): MutableState<SendItem?> =
    rememberSaveable(stateSaver = SendItemSaver) { mutableStateOf(null) }

/**
 * A tab of a profile and a post of the Fil ask for the « Envoyer » sheet as they ask for a route, and for a book of the
 * community, which [books] resolves on the phone's database; every other target is a route.
 */
internal fun EntryNavigator.openOrSend(target: Any, send: (SendItem) -> Unit, books: (CommunityBook) -> Unit,
    compose: (BubbleNavigation.Entry) -> Unit) =
    when (target) {
        is ProfileContentNavigation.SendTo -> send(SendItem.Share(target.card))
        is BubbleNavigation.Entry -> compose(target)
        is SendItem -> send(target)
        is CommunityBook -> openBook(target, books)
        else -> navigate(target)
    }

/**
 * « Envoyer en message » over every route, so that its snackbar stays once the sheet closed and the screen that asked
 * for it changed; over the tabs, the snackbar rises above their bar.
 */
@Composable
internal fun BoxScope.SendToLayer(item: SendItem?, stack: RouteStack, notices: NrNoticeTop,
    onClose: () -> Unit) {
    val cards = messageCards { route ->
        onClose()
        stack.push(route)
    }

    SendToScreen(item, SendToNavigation(cards, onClose) { route -> stack.push(route.asRoute()) },
        rootNoticePlace(stack, notices))
}
