package com.novelrealm.mobile.core.ui.bookcard

import androidx.compose.runtime.Immutable
import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.PostBookResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.novel.attachmentChapterLine
import com.novelrealm.mobile.core.ui.novel.veiledChapterLine

@Immutable
data class HeadingBook(
    val title: String,
    val cover: String?,
    val author: String? = null,
    val chapter: UiText? = null,
    val rating: Int? = null,
) {
    val selection: UiText get() = chapter ?: UiText.Resource(R.string.ui_chapter_whole_novel_label)
}

fun PostBookResponse.heading(veil: NrVeilReason?, rating: Int? = null): HeadingBook {
    val linked = chapterId != null || chapterRef != null
    val chapter = if (linked || displayNumber != null || chapterUnnumbered) {
        chapterLabel(veil, displayNumber, chapterTitle ?: chapterRef?.title)
    } else null

    return HeadingBook(title, coverImageUrl, author, chapter, rating)
}

fun MessageShareResponse.heading(veil: NrVeilReason?, short: Boolean = false,
    localNumber: Double? = null): HeadingBook {
    val number = if (chapterUnnumbered == true) null else localNumber ?: displayNumber
    val chapter = if (chapterId != null || chapterNumber != null || chapterRef != null) {
        chapterLabel(veil, number, chapterTitle ?: chapterRef?.title, short)
    } else null

    return HeadingBook(novelTitle, coverUrl, novelAuthor, chapter)
}

internal val PostBookResponse.displayNumber: Number?
    get() = chapterSourceNumber ?: displayChapterNumber(chapterRef, chapterNumber, chapterUnnumbered)

internal val MessageShareResponse.displayNumber: Number?
    get() = chapterSourceNumber ?: displayChapterNumber(chapterRef, chapterNumber, chapterUnnumbered)

// The chapter position is a fallback only for responses without a locator.
internal fun displayChapterNumber(ref: ChapterRefResponse?, fallback: Int?, unnumbered: Boolean? = false): Number? =
    when {
        unnumbered == true -> null
        ref == null -> fallback
        else -> ref.number
    }

private fun chapterLabel(veil: NrVeilReason?, number: Number?, title: String?, short: Boolean = false): UiText =
    if (veil != null) veiledChapterLine(number) else attachmentChapterLine(title.orEmpty(), number, short)

@Immutable
sealed interface BookPlacement {
    data object Inline : BookPlacement
    data class Post(val library: BookLibraryAction? = null) : BookPlacement
    data class Message(val library: BookLibraryAction? = null, val embedded: Boolean = false) : BookPlacement
    data class Composer(val remove: () -> Unit, val chooseChapter: (() -> Unit)? = null) : BookPlacement
}
