package com.novelrealm.mobile.core.ui.attachment.drawer

import androidx.compose.runtime.Composable
import com.novelrealm.client.model.QuoteResponse

data class SelectedNovel(val novelId: Long, val title: String, val cover: String?, val serverNovelId: Long?,
    val author: String? = null)

data class SelectedChapter(val chapterId: Long, val name: String, val number: Double?)

typealias AttachmentPanel = @Composable (AttachmentRequest, () -> Unit) -> Unit

sealed interface AttachmentRequest {
    class Novels(val pick: (SelectedNovel) -> Unit) : AttachmentRequest

    /** A null chapter selects the whole novel. */
    class Chapters(val novelId: Long, val selected: Long?, val pick: (SelectedChapter?) -> Unit) : AttachmentRequest

    class Quotes(val publishing: Boolean, val pick: (QuoteResponse) -> Unit) : AttachmentRequest
}
