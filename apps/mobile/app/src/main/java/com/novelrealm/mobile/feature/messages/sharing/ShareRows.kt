package com.novelrealm.mobile.feature.messages.sharing

import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.communitypick.PickChapter
import com.novelrealm.mobile.core.data.communitypick.PickNovel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.novel.chapterLine
import com.novelrealm.mobile.core.ui.novel.formatChapterNumber

/** The novels « Lus récemment » and « Reprendre » offer. */
private const val RECENT_NOVELS = 5

/**
 * A novel of the phone, or one of its chapters, that a message can share once the server knows it; [lastRead] is the
 * chapter of the novel read last, which its list of chapters marks.
 */
internal data class ShareBook(
    val novelId: Long,
    val title: String,
    val cover: String?,
    val chapterId: Long? = null,
    val chapterNumber: Double? = null,
    val lastRead: Long? = null,
)

/**
 * A row of the picker: a book of the phone, or a quote of the server as [card]; [direct] attaches at once, even where a
 * novel would open its chapters.
 */
internal data class ShareChoice(
    val label: UiText,
    val detail: UiText,
    val cover: String?,
    val book: ShareBook? = null,
    val card: MessageShareResponse? = null,
    val direct: Boolean = false,
    val current: Boolean = false,
) {
    val key: String get() = card?.let { "quote-${it.quoteId}" } ?: "book-${book?.novelId}-${book?.chapterId}"
}

private fun PickChapter.label(): UiText = chapterLine(name, number)

/** « Shadow Slave · Ch. 12 », or the novel alone for a chapter without a number, which its own line names. */
private fun recentLabel(novel: PickNovel, chapter: PickChapter): UiText = chapter.number?.let {
    UiText.Resource(R.string.messages_share_recent_chapter, listOf(novel.title, formatChapterNumber(it)))
} ?: UiText.Raw(novel.title)

/** The novels read last, for « Lus récemment », or their last chapter read, for « Reprendre ». */
internal fun recentReads(novels: List<PickNovel>, kind: MessageKind): List<ShareChoice> =
    novels.filter { it.lastRead != null }.take(RECENT_NOVELS).map { novel ->
        val chapter = novel.lastRead
        val book = ShareBook(novel.novelId, novel.title, novel.cover, lastRead = chapter?.chapterId)

        if (kind == MessageKind.CHAPTER && chapter != null) ShareChoice(recentLabel(novel, chapter),
            chapter.label(), novel.cover, book.copy(chapterId = chapter.chapterId, chapterNumber = chapter.number),
            direct = true)
        else novelChoice(novel)
    }

internal fun novelChoice(novel: PickNovel) = ShareChoice(UiText.Raw(novel.title),
    UiText.Resource(R.string.messages_preview_novel_label), novel.cover, ShareBook(novel.novelId, novel.title,
        novel.cover, lastRead = novel.lastRead?.chapterId))

/** The chapters of [book] whose number or title holds [query], the one read last marked. */
internal fun chapterChoices(book: ShareBook, chapters: List<PickChapter>, query: String) =
    chapters.filter { it.number?.let(::formatChapterNumber)?.contains(query) == true || it.name.contains(query, true) }
        .map {
            val chapter = book.copy(chapterId = it.chapterId, chapterNumber = it.number)

            ShareChoice(it.label(), UiText.Raw(book.title), book.cover, chapter,
                current = it.chapterId == book.lastRead)
        }

internal fun quoteChoice(quote: QuoteResponse) = ShareChoice(UiText.Raw(quote.quotedText),
    UiText.Raw(quote.novelTitle), quote.novelCoverUrl, card = MessageShareResponse(blockIndex = null,
        chapterId = quote.chapterId, chapterNumber = quote.chapterNumber, chapterRef = quote.chapterRef,
        coverUrl = quote.novelCoverUrl, novelId = quote.novelId, novelRef = quote.novelRef,
        novelTitle = quote.novelTitle, quoteId = quote.id, quoteText = quote.quotedText,
        spoiler = quote.spoiler, spoilerHidden = false))

/** The card a message sends for [book], by the server's ids [link] of its novel and chapter. */
internal fun ShareBook.card(link: LinkedBook) = MessageShareResponse(blockIndex = null,
    chapterId = link.serverChapterId.takeIf { chapterId != null }, chapterNumber = chapterNumber?.toInt(),
    chapterRef = null, coverUrl = cover, novelId = link.serverNovelId, novelRef = null, novelTitle = title,
    quoteId = null, quoteText = null, spoiler = false, spoilerHidden = false)
