package com.novelrealm.mobile.core.ui.attachment.drawer

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit

data class SelectedNovel(val novelId: Long, val title: String, val cover: String?, val serverNovelId: Long?,
    val author: String? = null)

data class SelectedChapter(val chapterId: Long, val name: String, val number: Double?)

typealias AttachmentPanel = @Composable (AttachmentRequest, NrSheetExit) -> Unit

sealed interface AttachmentRequest {
    class Novels(val pick: (SelectedNovel) -> Unit) : AttachmentRequest

    /** A null chapter selects the whole novel. */
    class Chapters(val novelId: Long, val selected: Long?, val pick: (SelectedChapter?) -> Unit) : AttachmentRequest

    /** The quotes of the member. A touch on the card of one, rather than on its words, may [open] it in full. */
    class Quotes(val use: QuoteUse, val excluded: Set<Long> = emptySet(), val open: ((QuoteResponse) -> Unit)? = null,
        val pick: (QuoteResponse) -> Unit) : AttachmentRequest
}

/** What a quote is picked for, which [label] names to a screen reader. */
enum class QuoteUse(@param:StringRes val label: Int) {
    PUBLISH(R.string.ui_attachment_quote_description),
    SEND(R.string.ui_attachment_quote_description),
    OPEN(R.string.common_open_quote),
}
