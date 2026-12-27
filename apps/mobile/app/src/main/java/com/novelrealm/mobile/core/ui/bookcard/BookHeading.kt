package com.novelrealm.mobile.core.ui.bookcard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.bookHeading
import com.novelrealm.mobile.core.designsystem.theme.messageHeading
import com.novelrealm.mobile.core.ui.favorite.BookLibraryButton
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelArtwork

@Composable
fun BookHeading(book: HeadingBook, placement: BookPlacement, modifier: Modifier = Modifier) {
    val editor = placement as? BookPlacement.Composer
    val stackLibrary = LocalDensity.current.fontScale >= NrSocialGeometry.LARGE_TEXT && placement.libraryAction != null
    val spacing = if (placement == BookPlacement.Inline) NrSpace.none else NrSpace.xs

    Box(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
            HeadingRow(book, placement, spacing, stackLibrary)

            if (stackLibrary) HeadingAction(book, placement)
        }

        if (editor != null) {
            RemoveAttachment(if (book.rating == null) R.string.feed_remove_novel_description
                else R.string.feed_remove_review_description, editor.remove, Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
private fun HeadingRow(book: HeadingBook, placement: BookPlacement, spacing: Dp, stackLibrary: Boolean) {
    val gap = when (placement) {
        BookPlacement.Inline -> NrSpace.md
        is BookPlacement.Message -> NrLayout.resultPadding
        else -> NrSpace.lg
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically) {
        HeadingCover(book, placement)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing)) {
            HeadingTitle(book.title, placement)
            HeadingDetails(book, placement)

            if (!stackLibrary) HeadingAction(book, placement)
        }
    }
}

@Composable
private fun HeadingDetails(book: HeadingBook, placement: BookPlacement) {
    if (placement == BookPlacement.Inline) return CardLine(book)

    if (book.chapter == null) AuthorLine(book.author)
    else if (placement !is BookPlacement.Composer) ChapterLine(book)

    book.rating?.let { HeadingRating(it, placement) }
}

@Composable
private fun HeadingCover(book: HeadingBook, placement: BookPlacement) {
    if (placement == BookPlacement.Inline) return BookThumb(book.cover)

    val size = when {
        placement is BookPlacement.Message && placement.embedded -> DpSize(40.dp, 58.dp)
        placement is BookPlacement.Message && book.chapter != null -> DpSize(46.dp, 67.dp)
        placement is BookPlacement.Message -> DpSize(54.dp, 78.dp)
        book.chapter != null -> DpSize(60.dp, 87.dp)
        else -> DpSize(84.dp, 122.dp)
    }

    NovelArtwork(book.cover, null, Modifier.size(size), CoverFrame(shape = NrShape.tiny))
}

@Composable
private fun HeadingTitle(title: String, placement: BookPlacement) {
    val type = MaterialTheme.typography
    val style = when (placement) {
        BookPlacement.Inline -> type.titleSmall
        is BookPlacement.Message -> type.messageHeading
        else -> type.bookHeading
    }

    val inset = if (placement is BookPlacement.Composer) NrSpace.section else NrSpace.none

    val role = if (placement == BookPlacement.Inline) NrTextRole.Item else NrTextRole.Title

    NrText(role, title, Modifier.padding(end = inset),
        NrTextOptions(color = MaterialTheme.colorScheme.onSurface, style = style,
            maxLines = if (placement == BookPlacement.Inline) 1 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis))
}

@Composable
private fun CardLine(book: HeadingBook) {
    val text = book.chapter?.resolve() ?: book.author ?: stringResource(R.string.common_novel_label)

    Row(verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Secondary, text, Modifier.weight(1f, fill = false),
            NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis))
        book.rating?.let { BookStars(it, Modifier.padding(start = NrSpace.xs)) }
    }
}

@Composable
private fun AuthorLine(author: String?) {
    val tint = MaterialTheme.colorScheme.onSurfaceVariant
    val text = author?.takeIf(String::isNotBlank) ?: stringResource(R.string.novel_unknown_author_label)

    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        NrIcon(NrIconSpec(Icons.Outlined.PersonOutline, null, NrSize.iconMeta), tint = tint)
        NrText(NrTextRole.Secondary, text,
            options = NrTextOptions(color = tint, maxLines = 1, overflow = TextOverflow.Ellipsis))
    }
}

@Composable
private fun ChapterLine(book: HeadingBook) {
    val colors = MaterialTheme.colorScheme

    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.size(NrSpace.sm).background(colors.primary, NrShape.circle))
        NrText(NrTextRole.Secondary, book.selection.resolve(),
            options = NrTextOptions(color = colors.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis))
    }
}

@Composable
private fun HeadingRating(rating: Int, placement: BookPlacement) {
    val size = if (placement is BookPlacement.Message) BookStarSize.Attachment else BookStarSize.Heading

    BookStars(rating, Modifier.padding(top = NrSpace.sm), size)
}

@Composable
private fun HeadingAction(book: HeadingBook, placement: BookPlacement) {
    if (placement is BookPlacement.Composer) {
        placement.chooseChapter?.takeIf { book.rating == null }?.let { ChapterSelection(book.selection, it) }

        return
    }

    if (book.chapter != null) return

    placement.libraryAction?.let { BookLibraryButton(it, short = placement is BookPlacement.Message) }
}

private val BookPlacement.libraryAction get() = when (this) {
    is BookPlacement.Post -> library
    is BookPlacement.Message -> library
    else -> null
}
