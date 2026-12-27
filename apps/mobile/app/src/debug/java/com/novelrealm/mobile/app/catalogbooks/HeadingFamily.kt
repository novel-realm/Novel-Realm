package com.novelrealm.mobile.app.catalogbooks

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import com.novelrealm.mobile.app.catalog.CatalogFamily
import com.novelrealm.mobile.app.catalogscenes.books
import com.novelrealm.mobile.core.designsystem.brand.NrQuill
import com.novelrealm.mobile.core.designsystem.shape.NrComposerShape
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerStyle
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerToggle
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.bookcard.BookBackdrop
import com.novelrealm.mobile.core.ui.bookcard.BookHeading
import com.novelrealm.mobile.core.ui.bookcard.BookPlacement
import com.novelrealm.mobile.core.ui.bookcard.BookSurface
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.novel.attachmentChapterLine
import com.novelrealm.mobile.core.ui.novel.veiledChapterLine

private const val HALF_OPEN = 0.5f
private val novel = catalogCard(books.first()).run { HeadingBook(title, coverUrl, author) }
private val review = catalogCard(books.last()).run { HeadingBook(title, coverUrl, author, rating = 4) }
private val chapter = novel.copy(chapter = attachmentChapterLine("La vigie", 3, short = false))
private val hidden = novel.copy(chapter = veiledChapterLine(118))

internal val HeadingFamily = CatalogFamily("Partages", "sharing") { SharingExamples() }

@Composable
private fun SharingExamples() {
    var added by rememberSaveable { mutableStateOf(false) }
    val library = if (added) BookLibraryAction.InLibrary else BookLibraryAction.Add { added = true }

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .background(MaterialTheme.colorScheme.background)) {
        ExamplePost(novel, BookLibraryAction.InLibrary)
        ExamplePost(chapter, null)
        ExamplePost(review, library)
        ExamplePost(hidden, null)
        ExampleComposer()

        Column(Modifier.padding(NrSpace.lg), verticalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
            ExampleMessage(novel, BookPlacement.Message(library))
            ExampleMessage(chapter, BookPlacement.Message())
            ExampleMessage(novel, BookPlacement.Message(embedded = true))
            AttachmentExamples(novel, review)
            SpoilerExamples()
            QuillExamples()
        }
    }
}

@Composable
private fun ExamplePost(book: HeadingBook, action: BookLibraryAction?) {
    BookBackdrop(book.cover, BookSurface.Post) {
        BookHeading(book, BookPlacement.Post(action),
            Modifier.padding(horizontal = NrSpace.lg).padding(top = NrSpace.lg, bottom = NrSpace.hero))
    }
}

@Composable
private fun ExampleComposer() {
    var selected by rememberSaveable { mutableStateOf(false) }
    var visible by rememberSaveable { mutableStateOf(true) }
    val book = if (selected) novel.copy(chapter = attachmentChapterLine("La vigie", 3, short = true)) else novel

    if (visible) {
        BookBackdrop(book.cover, BookSurface.Composer) {
            BookHeading(book, BookPlacement.Composer({ visible = false }, { selected = !selected }),
                Modifier.padding(NrSpace.lg))
        }
    }
}

@Composable
private fun ExampleMessage(book: HeadingBook, placement: BookPlacement.Message) {
    BookBackdrop(book.cover, BookSurface.Message, Modifier.clip(NrShape.large)) {
        BookHeading(book, placement, Modifier.padding(NrSpace.md))
    }
}

@Composable
private fun SpoilerExamples() {
    var marked by rememberSaveable { mutableStateOf(true) }
    var beyond by rememberSaveable { mutableStateOf(true) }

    Row {
        NrSpoilerToggle(marked, style = NrSpoilerStyle.Labelled) { marked = !marked }
        NrSpoilerToggle(beyond) { beyond = !beyond }
    }

    if (marked) NrSpoilerLine(NrVeilReason.Marked, { marked = false })

    if (beyond) NrSpoilerLine(NrVeilReason.Beyond, { beyond = false })
}

@Composable
private fun QuillExamples() {
    val colors = MaterialTheme.colorScheme

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
        listOf(0f, HALF_OPEN, 1f).forEach { fraction ->
            val width = if (fraction == 1f) Modifier.weight(1f) else Modifier
            val side = NrSize.field

            Box(width.size(side * (1f + fraction), side).background(colors.primary, NrComposerShape(fraction)),
                contentAlignment = Alignment.Center) {
                NrQuill(NrSize.iconState, tint = colors.onPrimary)
            }
        }
    }
}

@Preview(name = "Light", uiMode = Configuration.UI_MODE_NIGHT_NO, heightDp = 1900)
@Preview(name = "Dark", uiMode = Configuration.UI_MODE_NIGHT_YES, heightDp = 1900)
@Composable
private fun SharingPreview() {
    NovelRealmTheme { SharingExamples() }
}
