package com.novelrealm.mobile.feature.messages.sendto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import com.novelrealm.mobile.feature.messages.sharing.withLibrary

/**
 * « Envoyer en message » from where the item is: the sheet while [item] is set, then what became of the item with
 * « Voir », which opens the conversation of the one person, or the messages for several. The root draws it over every
 * screen, so the snackbar stays after the sheet closed, and waits for the next one to close; [modifier] places it.
 */
@Composable
internal fun SendToScreen(item: SendItem?, navigation: SendToNavigation, modifier: Modifier = Modifier,
    viewModel: SendToViewModel = viewModel(factory = SendToViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(navigation.onClose)

    SideEffect(item) { viewModel.onAction(if (item == null) SendToAction.Close else SendToAction.Open(item)) }
    SideEffect(state.done) { if (state.done) close() }

    if (item != null && state.item == item && !state.done) {
        SendToSheet(state, navigation.cards.withLibrary(viewModel.library), viewModel::onAction, navigation.onClose)
    }

    val receipts = if (item == null) state.receipts else emptyList()
    val view = UiText.Resource(R.string.messages_send_view)
    val notices = receipts.map { NrNotice(it.id, it.message, view.takeIf { _ -> it.holds }) }

    NrSnackbarHost(NrNoticeQueue(notices) { id, result ->
        val receipt = receipts.firstOrNull { it.id == id }

        if (result == NrNoticeResult.Performed && receipt != null) navigation.onOpen(receipt.route())

        viewModel.onAction(SendToAction.Acknowledge(id))
    }, modifier)
}

private fun SendReceipt.route(): Any = conversationId?.let { ConversationRoute(conversationId = it) } ?: MailboxRoute()

/** [onClose] lets the item go once sent or dismissed; [onOpen] opens the route that « Voir » asks for. */
data class SendToNavigation(val cards: MessageCardNavigation, val onClose: () -> Unit, val onOpen: (route: Any) -> Unit)
