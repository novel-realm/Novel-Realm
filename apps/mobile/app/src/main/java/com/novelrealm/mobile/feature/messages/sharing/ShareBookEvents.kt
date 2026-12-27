package com.novelrealm.mobile.feature.messages.sharing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.messageoutbox.DraftBook
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction

internal class ShareBookEvents(val attachments: AttachmentPanel, val pick: (ConversationAction.Share) -> Unit,
    val dismiss: () -> Unit)

@Composable
internal fun ShareBookPanel(kind: MessageKind, draft: MessageDraft, events: ShareBookEvents,
    viewModel: ShareBookViewModel = viewModel(factory = ShareBookViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val novel = state.novel
    val send = viewModel::onAction
    val dismiss = {
        send(ShareBookAction.Close)
        events.dismiss()
    }

    when {
        kind == MessageKind.QUOTE -> events.attachments(AttachmentRequest.Quotes(publishing = false) { quote ->
            val card = CardPassage.from(quote).messageShare(quote.id).copy(chapterId = quote.chapterId,
                spoiler = quote.spoiler, card = quote.card)

            events.pick(ConversationAction.Share(MessageKind.QUOTE, card))
        }, dismiss)

        novel == null && kind == MessageKind.CHAPTER -> ChapterPicker(draft, events, send)
        novel == null -> events.attachments(AttachmentRequest.Novels {
            send(ShareBookAction.Link(it, null))
        }, dismiss)

        state.card != null -> SideEffect(state.card) {
            state.card?.let {
                send(ShareBookAction.Close)
                events.pick(ConversationAction.Share(state.kind, it, DraftBook(novel.novelId,
                    state.chapter?.chapterId, state.chapter?.number)))
            }
        }

        else -> NrSheet(NrSheetSpec(novel.title), dismiss) {
            val error = state.error

            if (error == null) NrLoadingFooter()
            else NrPageError(error.resolve(), { send(ShareBookAction.Retry) })
        }
    }
}

@Composable
private fun ChapterPicker(draft: MessageDraft, events: ShareBookEvents, send: (ShareBookAction) -> Unit) {
    val selected = draft.book ?: return
    val share = draft.share ?: return
    val novel = SelectedNovel(selected.novelId, share.novelTitle, share.coverUrl, share.novelId, share.novelAuthor)

    events.attachments(AttachmentRequest.Chapters(selected.novelId, selected.chapterId) {
        send(ShareBookAction.Link(novel, it))
    }, events.dismiss)
}
