package com.novelrealm.mobile.feature.messages.sharing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.QuoteUse
import com.novelrealm.mobile.core.ui.attachment.drawer.SelectedNovel
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction

internal class ShareBookEvents(val attachments: AttachmentPanel, val pick: (ConversationAction.Share) -> Unit,
    val exit: NrSheetExit)

@Composable
internal fun ShareBookPanel(kind: MessageKind, draft: MessageDraft, events: ShareBookEvents,
    viewModel: ShareBookViewModel = viewModel(factory = ShareBookViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val novel = state.novel
    val send = viewModel::onAction
    val exit = events.exit.closing {
        send(ShareBookAction.Close)
        events.exit.close()
    }

    val chosen = state.chosen

    when {
        chosen != null -> SideEffect(chosen) {
            send(ShareBookAction.Close)
            events.pick(chosen)
        }

        kind == MessageKind.QUOTE -> events.attachments(AttachmentRequest.Quotes(QuoteUse.SEND) {
            send(ShareBookAction.Quote(it))
        }, exit)

        novel == null && kind == MessageKind.CHAPTER -> ChapterPicker(draft, events, send)
        novel == null -> events.attachments(AttachmentRequest.Novels {
            send(ShareBookAction.Link(it, null))
        }, exit)

        else -> NrSheet(NrSheetSpec(novel.title), exit) {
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
    }, events.exit)
}
