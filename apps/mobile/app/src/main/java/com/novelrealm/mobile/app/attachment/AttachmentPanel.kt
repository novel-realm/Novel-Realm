package com.novelrealm.mobile.app.attachment

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.ui.attachment.chapter.ChapterDrawer
import com.novelrealm.mobile.core.ui.attachment.chapter.ChapterDrawerChoices
import com.novelrealm.mobile.core.ui.attachment.chapter.rememberChapterDrawerState
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.novel.NovelDrawer
import com.novelrealm.mobile.core.ui.attachment.novel.rememberNovelDrawerState
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteDrawer
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteReads
import com.novelrealm.mobile.core.ui.attachment.quote.rememberQuoteDrawerState

internal val LocalChapterChoices = staticCompositionLocalOf<ChapterDrawerChoices> { error("No signed-in session") }

@Composable
internal fun AttachmentPanel(request: AttachmentRequest, exit: NrSheetExit) {
    val sources = attachmentSources()

    when (request) {
        is AttachmentRequest.Novels -> NovelDrawer(rememberNovelDrawerState(sources::novels), request.pick, exit)
        is AttachmentRequest.Chapters -> {
            val id = request.novelId
            val selected = request.selected

            key(id, selected) {
                val choices = LocalChapterChoices.current.forNovel(id)
                val state = rememberChapterDrawerState(sources.chapters(id, selected), choices)

                ChapterDrawer(state, request, exit)
            }
        }
        is AttachmentRequest.Quotes -> {
            val state = rememberQuoteDrawerState(QuoteReads(sources::quotes, sources::counts, sources::cards))

            QuoteDrawer(state, request, exit)
        }
    }
}
