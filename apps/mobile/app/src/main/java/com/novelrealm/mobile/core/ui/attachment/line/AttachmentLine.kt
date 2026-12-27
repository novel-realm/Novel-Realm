package com.novelrealm.mobile.core.ui.attachment.line

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.attachment.quote.QUOTE_THUMBNAIL_WIDTH
import com.novelrealm.mobile.core.ui.attachment.quote.QuoteImage
import com.novelrealm.mobile.core.ui.attachment.quote.QuotePrint
import com.novelrealm.mobile.core.ui.attachment.quote.rememberQuotePrint
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.bookcard.BookStarSize
import com.novelrealm.mobile.core.ui.bookcard.BookStars
import com.novelrealm.mobile.core.ui.bookcard.ChapterSelection
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.core.ui.bookcard.RemoveAttachment
import com.novelrealm.mobile.core.ui.gif.AnimatedGif
import com.novelrealm.mobile.core.ui.gif.GifBadge
import com.novelrealm.mobile.core.ui.gif.GifSource
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelArtwork
import com.novelrealm.mobile.core.ui.novel.chapterLine

enum class AttachmentPlace { Bubble, Message }

@Immutable
sealed interface Attachment {
    @get:StringRes val removeLabel: Int

    data class Book(val book: HeadingBook, val chooseChapter: (() -> Unit)? = null) : Attachment {
        override val removeLabel get() = if (book.rating == null) R.string.feed_remove_novel_description
            else R.string.feed_remove_review_description
    }

    data class Quote(val title: String, val chapter: UiText, val print: QuotePrint) : Attachment {
        override val removeLabel get() = R.string.feed_remove_card_description
    }

    data class Post(val author: AvatarIdentity?) : Attachment {
        override val removeLabel get() = R.string.feed_remove_card_description
    }

    data class Gif(val url: String, val preview: String) : Attachment {
        override val removeLabel get() = R.string.ui_composer_remove_gif_description
    }
}

@Composable
internal fun attachedQuote(title: String, chapter: Number?, print: suspend (Int) -> Bitmap?): Attachment.Quote {
    val thumbnail = rememberQuotePrint(QUOTE_THUMBNAIL_WIDTH, print)

    return Attachment.Quote(title, chapterLine("", chapter), thumbnail)
}

@Composable
fun AttachmentLine(item: Attachment, place: AttachmentPlace, onRemove: (() -> Unit)?, modifier: Modifier = Modifier) {
    val frame = if (place == AttachmentPlace.Message) {
        Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, NrShape.large).padding(NrSpace.sm)
    } else Modifier

    Row(modifier.fillMaxWidth().then(frame), horizontalArrangement = Arrangement.spacedBy(NrSpace.md),
        verticalAlignment = Alignment.CenterVertically) {
        AttachmentPicture(item, place)
        Column(Modifier.weight(1f)) {
            when (item) {
                is Attachment.Book -> AttachedBook(item)
                is Attachment.Quote -> {
                    AttachmentTitle(item.title)
                    AttachmentDetail(item.chapter.resolve())
                }
                is Attachment.Post -> {
                    AttachmentTitle(stringResource(R.string.common_post_label))
                    item.author?.let { AttachmentDetail(it.displayName()) }
                }
                is Attachment.Gif -> AttachmentDetail(stringResource(R.string.ui_composer_gif_description))
            }
        }

        if (onRemove != null) RemoveAttachment(item.removeLabel, onRemove)
    }
}

@Composable
private fun AttachmentPicture(item: Attachment, place: AttachmentPlace) {
    val small = place == AttachmentPlace.Message

    when (item) {
        is Attachment.Post -> item.author?.let { UserAvatar(it, NrSize.iconState) }
        is Attachment.Book -> AttachedCover(item.book, place)
        is Attachment.Quote -> {
            val size = if (small) DpSize(52.dp, 65.dp) else DpSize(58.dp, 72.dp)
            val picture = Modifier.size(size).clip(NrShape.small)

            QuoteImage(item.print, null, picture)
        }
        is Attachment.Gif -> {
            Box(Modifier.size(104.dp, 72.dp).clip(NrShape.medium)) {
                AnimatedGif(GifSource(item.url, item.preview.ifBlank { item.url }))
                GifBadge(Modifier.align(Alignment.BottomStart).padding(NrSocialGeometry.lineGap))
            }
        }
    }
}

@Composable
private fun AttachedCover(book: HeadingBook, place: AttachmentPlace) {
    val size = if (place == AttachmentPlace.Message) DpSize(44.dp, 64.dp) else DpSize(50.dp, 72.dp)

    NovelArtwork(book.cover, null, Modifier.size(size), CoverFrame(shape = NrShape.tiny))
}

@Composable
private fun AttachedBook(item: Attachment.Book) {
    val book = item.book

    AttachmentTitle(book.title)

    when {
        book.rating != null -> BookStars(book.rating, Modifier.padding(top = NrSpace.hair), BookStarSize.Attachment)
        item.chooseChapter != null -> ChapterSelection(book.selection, item.chooseChapter)
        else -> AttachmentDetail(book.selection.resolve())
    }
}

@Composable
private fun AttachmentTitle(title: String) {
    NrText(NrTextRole.Post, title, options = NrTextOptions(fontWeight = FontWeight.Medium, maxLines = 1,
        overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface))
}

@Composable
private fun AttachmentDetail(text: String) {
    NrText(NrTextRole.Detail, text, options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis,
        color = MaterialTheme.colorScheme.onSurfaceVariant))
}
