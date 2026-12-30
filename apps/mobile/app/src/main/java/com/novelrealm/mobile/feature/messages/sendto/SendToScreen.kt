package com.novelrealm.mobile.feature.messages.sendto

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.sendto.QuoteShareActions
import com.novelrealm.mobile.core.data.sendto.SendToForm
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import com.novelrealm.mobile.feature.messages.sharing.withLibrary

/** The receipt outlives the sheet and waits for any open one to close. */
@Composable
internal fun SendToScreen(form: SendToForm?, navigation: SendToNavigation, modifier: Modifier = Modifier,
    viewModel: SendToViewModel = viewModel(viewModelStoreOwner = rememberViewModelStoreOwner(),
        factory = SendToViewModel.Factory)) {
    val request = form?.request
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(navigation.onClose)

    val kept = rememberSaveable(request, saver = keptDraftSaver { viewModel.uiState.value }) { KeptDraft(null) }
    SideEffect(request) {
        viewModel.onAction(request?.let { SendToAction.Open(it.item, it.start, kept.draft) } ?: SendToAction.Close)
    }

    val current = request != null && state.item == request.item
    SideEffect(current, state.done) { if (current && state.done) close() }

    val cards = navigation.cards.withLibrary(viewModel.library)
    val view = if (current && !state.done && !form.covered) SendToView(state, cards, navigation.share) else null

    NrSheetPresence(view, navigation.onClose) { shown, exit -> SendToSheet(shown, viewModel::onAction, exit) }

    val receipts = if (request == null) state.receipts else emptyList()

    SendNotices(receipts, navigation.onOpen, viewModel::onAction, modifier)
}

@Composable
private fun SendNotices(receipts: List<SendReceipt>, open: (Any) -> Unit, onAction: (SendToAction) -> Unit,
    modifier: Modifier = Modifier) {
    val view = UiText.Resource(R.string.messages_send_view)
    val notices = receipts.map { NrNotice(it.id, it.message, view.takeIf { _ -> it.holds }) }

    NrSnackbarHost(NrNoticeQueue(notices) { id, result ->
        val receipt = receipts.firstOrNull { it.id == id }

        if (result == NrNoticeResult.Performed && receipt != null) open(receipt.route())

        onAction(SendToAction.Acknowledge(id))
    }, modifier)
}

/** The draft of a form that Android closed with the app, null on a form opened since. */
private class KeptDraft(val draft: SendDraft?)

/**
 * Reads the [form] when Android saves it. Its ViewModel cannot save it: under [rememberViewModelStoreOwner], a
 * SavedStateHandle is lost with the process.
 */
private fun keptDraftSaver(form: () -> SendToUiState) = Saver<KeptDraft, String>(
    save = { _ -> form().unsentDraft()?.let { bookRefJson.encodeToString(it) } },
    restore = { KeptDraft(bookRefJson.decodeFromString<SendDraft>(it)) },
)

private fun SendReceipt.route(): Any = conversationId?.let { ConversationRoute(conversationId = it) } ?: MailboxRoute()

/** [onClose] lets the item go once sent or dismissed; [onOpen] opens the route that « Voir » asks for. */
internal data class SendToNavigation(val cards: MessageCardNavigation, val share: QuoteShareActions,
    val onClose: () -> Unit, val onOpen: (route: Any) -> Unit)
