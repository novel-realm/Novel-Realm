package com.novelrealm.mobile.app.catalogbooks

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import com.novelrealm.mobile.R
import com.novelrealm.mobile.app.catalogscenes.books
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneSet
import com.novelrealm.mobile.core.data.cardprint.drafting.SceneText
import com.novelrealm.mobile.core.data.cardprint.thumbnail.thumbnailCard
import com.novelrealm.mobile.core.ui.attachment.line.PhotoAttachment
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.ui.attachment.line.Attachment
import com.novelrealm.mobile.core.ui.attachment.line.AttachmentLine
import com.novelrealm.mobile.core.ui.attachment.line.AttachmentPlace
import com.novelrealm.mobile.core.ui.attachment.line.attachedQuote
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.core.ui.novel.attachmentChapterLine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val pictures = listOf(R.drawable.catalog_atlas, R.drawable.catalog_forest, R.drawable.catalog_sea)
    .map { PhotoAttachment("android.resource://com.novelrealm.mobile/$it") }

@Composable
internal fun AttachmentExamples(novel: HeadingBook, review: HeadingBook, modifier: Modifier = Modifier) {
    var chapter by remember { mutableStateOf(false) }
    val selected = if (chapter) novel.copy(chapter = attachmentChapterLine("La vigie", 3, short = true)) else novel
    val choose = { chapter = !chapter }
    val quote = examplePrint(novel)
    val still = pictures.last().path

    SampleLine(Attachment.Book(selected, choose), AttachmentPlace.Bubble, modifier)
    SampleLine(Attachment.Book(review), AttachmentPlace.Bubble)
    SampleLine(Attachment.Gif(still, still), AttachmentPlace.Bubble)
    SampleLine(Attachment.Book(selected, choose), AttachmentPlace.Message)
    SampleLine(quote, AttachmentPlace.Message)

    var photos by remember { mutableStateOf(pictures) }

    AttachmentLine(photos, { photos = photos.filterIndexed { index, _ -> it != index } })
}

@Composable
private fun SampleLine(item: Attachment, place: AttachmentPlace, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(true) }

    if (visible) AttachmentLine(item, place, { visible = false }, modifier)
}

@Composable
private fun examplePrint(novel: HeadingBook, worker: CoroutineDispatcher = Dispatchers.Default): Attachment.Quote {
    val resources = LocalResources.current

    return attachedQuote(novel.title, 2) { width ->
        withContext(worker) {
            val passage = CardPassage("La mer s’était retirée pendant la nuit.", 1, novel.title,
                novel.cover, 2, "La vigie", novel.author)
            val scenes = SceneSet(resources)

            scenes.show(BitmapFactory.decodeResource(resources, books.first().art), null)
            scenes.print(thumbnailCard(null, null), SceneText(passage, null), width)
        }
    }
}
