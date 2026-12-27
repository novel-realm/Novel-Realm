package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.NovelRefResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.bookcard.displayChapterNumber
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.core.ui.novel.chapterNumberArgument
import kotlinx.serialization.Serializable

/**
 * The passage a quote card prints. [chapter] is the position used to find a saved design. The printed number comes
 * from the locator, the reader or, for a draft saved without either, the position.
 */
@Serializable
data class CardPassage(
    val original: String,
    val novelId: Long,
    val novel: String,
    val cover: String?,
    val chapter: Int,
    val chapterTitle: String,
    val author: String? = null,
    val novelRef: NovelRefResponse? = null,
    val chapterRef: ChapterRefResponse? = null,
    val sourceNumber: Double? = displayChapterNumber(chapterRef, chapter)?.toDouble(),
) {
    val reference: UiText get() = sourceNumber?.let {
        UiText.Resource(R.string.ui_card_reference_label, listOf(novel, chapterNumberArgument(it)))
    } ?: UiText.Raw(novel)

    /** The card a message carries for the owner's quote [quoteId] of this passage. */
    fun messageShare(quoteId: Long) = MessageShareResponse(blockIndex = null, chapterId = chapterRef?.chapterId,
        chapterNumber = chapter, chapterSourceNumber = sourceNumber?.toBigDecimal(),
        chapterUnnumbered = sourceNumber == null, coverUrl = cover, novelId = novelId,
        novelTitle = novel, quoteId = quoteId, quoteText = original, spoiler = false, spoilerHidden = false,
        chapterRef = chapterRef, novelRef = novelRef, novelAuthor = author, chapterTitle = chapterTitle)

    companion object {
        fun from(quote: QuoteResponse): CardPassage = CardPassage(
            quote.quotedText, quote.novelId, quote.novelRef?.title ?: quote.novelTitle,
            quote.novelRef?.cover ?: quote.novelCoverUrl, quote.chapterNumber, quote.chapterTitle,
            quote.novelAuthor, quote.novelRef, quote.chapterRef,
        )

        fun from(post: SocialPostResponse): CardPassage? =
            if (post.book == null || post.content?.quotedText.isNullOrBlank()) null else tile(post)

        /** A veiled profile tile has no words yet and keeps its place in the grid. */
        internal fun tile(post: SocialPostResponse): CardPassage {
            val book = post.book

            return CardPassage(post.content?.quotedText.orEmpty(), book?.novelId ?: 0, book?.title.orEmpty(),
                book?.coverImageUrl, book?.chapterNumber ?: 0, book?.chapterTitle.orEmpty(), book?.author,
                book?.novelRef, book?.chapterRef, book?.displayNumber?.toDouble())
        }

        internal fun from(share: MessageShareResponse): CardPassage? {
            val words = share.quoteText?.takeUnless { share.spoilerHidden } ?: return null

            return CardPassage(words, share.novelId, share.novelTitle, share.coverUrl, share.chapterNumber ?: 0,
                share.chapterTitle.orEmpty(), share.novelAuthor, share.novelRef, share.chapterRef,
                share.displayNumber?.toDouble())
        }
    }
}
