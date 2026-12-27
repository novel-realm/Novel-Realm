package com.novelrealm.mobile.app.attachment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.novelrealm.mobile.app.cardprinter.cardPrinting
import com.novelrealm.mobile.core.ui.attachment.chapter.ChapterDrawer
import com.novelrealm.mobile.core.ui.attachment.chapter.rememberChapterDrawerState
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.novel.NovelDrawer
import com.novelrealm.mobile.core.ui.attachment.novel.rememberNovelDrawerState
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteDrawer
import com.novelrealm.mobile.core.ui.attachment.quote.rememberQuoteDrawerState

@Composable
internal fun AttachmentPanel(request: AttachmentRequest, dismiss: () -> Unit) {
    val printer = cardPrinting()

    key(printer.account) {
        val sources = attachmentSources()

        when (request) {
            is AttachmentRequest.Novels -> NovelDrawer(rememberNovelDrawerState(sources::novels), request.pick, dismiss)
            is AttachmentRequest.Chapters -> {
                val id = request.novelId
                val selected = request.selected

                key(id, selected) {
                    val state = rememberChapterDrawerState { sources.chapters(id, selected) }

                    ChapterDrawer(state, request, dismiss)
                }
            }
            is AttachmentRequest.Quotes -> {
                val state = rememberQuoteDrawerState(sources::quotes, sources::counts)

                QuoteDrawer(state, request, printer.printQuote, dismiss)
            }
        }
    }
}
