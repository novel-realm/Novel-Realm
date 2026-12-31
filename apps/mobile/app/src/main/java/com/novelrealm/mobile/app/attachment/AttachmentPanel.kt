package com.novelrealm.mobile.app.attachment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.retain.retain
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.ui.attachment.chapter.ChapterDrawer
import com.novelrealm.mobile.core.ui.attachment.chapter.ChapterDrawerChoices
import com.novelrealm.mobile.core.ui.attachment.chapter.rememberChapterDrawerState
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.novel.NovelDrawer
import com.novelrealm.mobile.core.ui.attachment.novel.rememberNovelDrawerState
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteDrawer
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteReads
import com.novelrealm.mobile.core.ui.attachment.quote.rememberQuoteDrawerState

@Composable
internal fun rememberAttachmentPanel(): AttachmentPanel {
    val choices = retain { ChapterDrawerChoices() }

    return { request, exit -> AttachmentPanel(request, exit, choices) }
}

@Composable
private fun AttachmentPanel(request: AttachmentRequest, exit: NrSheetExit, choices: ChapterDrawerChoices) {
    val sources = attachmentSources()

    when (request) {
        is AttachmentRequest.Novels -> NovelDrawer(rememberNovelDrawerState(sources::novels), request.pick, exit)
        is AttachmentRequest.Chapters -> {
            val id = request.novelId
            val selected = request.selected

            key(id, selected) {
                val state = rememberChapterDrawerState(sources.chapters(id, selected), choices.forNovel(id))

                ChapterDrawer(state, request, exit)
            }
        }
        is AttachmentRequest.Quotes -> {
            val state = rememberQuoteDrawerState(QuoteReads(sources::quotes, sources::counts, sources::cards))

            QuoteDrawer(state, request, exit)
        }
    }
}
