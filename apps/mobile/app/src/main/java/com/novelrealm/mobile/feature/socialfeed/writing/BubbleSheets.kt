package com.novelrealm.mobile.feature.socialfeed.writing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.QuoteUse
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerPanel
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleSheet
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleUiState

@Composable
internal fun BubbleSheets(state: BubbleUiState, send: (BubbleAction) -> Unit, navigation: BubbleNavigation) {
    val close = { send(BubbleAction.Open(null)) }

    state.message?.let { message ->
        val notice = NrNoticeQueue(listOf(NrNotice("bubble-$message", message))) { _, _ ->
            send(BubbleAction.ClearMessage)
        }

        Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.TopCenter) { NrSnackbarHost(notice) }
    }

    val request = when (state.sheet) {
        BubbleSheet.Book -> AttachmentRequest.Novels { send(BubbleAction.PickBook(it)) }
        BubbleSheet.Chapter -> {
            state.draft.book?.let { book ->
                AttachmentRequest.Chapters(book.localNovelId, book.veilingChapterId) {
                    send(BubbleAction.PickChapter(it))
                }
            }
        }
        BubbleSheet.Cards -> AttachmentRequest.Quotes(QuoteUse.PUBLISH) { send(BubbleAction.PickCard(it)) }
        BubbleSheet.Gif, null -> null
    }

    NrSheetPresence(request, close) { shown, exit -> navigation.attachments(shown, exit) }
    NrSheetPresence(BubbleSheet.Gif.takeIf { it == state.sheet }, close) { _, exit ->
        GifPickerPanel(state.picker, { send(BubbleAction.Picker(it)) }, { send(BubbleAction.PickGif(it)) }, exit)
    }
}
