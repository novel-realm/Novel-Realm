package com.novelrealm.mobile.feature.socialfeed.writing

import android.graphics.Bitmap
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.carddesign.toWire
import com.novelrealm.mobile.core.data.composer.DraftCard
import com.novelrealm.mobile.core.data.composer.attachment
import com.novelrealm.mobile.core.data.composer.heading
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.activity.MediaGrid
import com.novelrealm.mobile.core.ui.activity.PostGif
import com.novelrealm.mobile.core.ui.activity.PostMediaActions
import com.novelrealm.mobile.core.ui.activity.PrintedQuoteCard
import com.novelrealm.mobile.core.ui.activity.imagesRatio
import com.novelrealm.mobile.core.ui.attachment.line.AttachedPhoto
import com.novelrealm.mobile.core.ui.attachment.line.Attachment
import com.novelrealm.mobile.core.ui.attachment.line.AttachmentLine
import com.novelrealm.mobile.core.ui.attachment.line.AttachmentPlace
import com.novelrealm.mobile.core.ui.attachment.line.PhotoAttachment
import com.novelrealm.mobile.core.ui.attachment.line.RemoveBadge
import com.novelrealm.mobile.core.ui.attachment.line.attachedQuote
import com.novelrealm.mobile.core.ui.bookcard.BookHeading
import com.novelrealm.mobile.core.ui.bookcard.BookPlacement
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleAction
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleNavigation
import com.novelrealm.mobile.feature.socialfeed.bubble.BubbleSheet
import com.novelrealm.mobile.feature.socialfeed.bubblemotion.BubbleMotion

@Composable
internal fun BubbleAttachments(tools: BubbleTools, navigation: BubbleNavigation, frame: BubbleMotion,
    modifier: Modifier = Modifier) {
    val draft = tools.state.draft
    val full = frame.full
    val inset = NrLayout.resultPadding
    val end = if (full) inset else NrSpace.md
    val motion = materialAppearance().motion
    val settled = frame.expansion == 0f || frame.expansion == 1f
    val size = if (settled && motion.decorated) Modifier.animateContentSize(motion.effect()) else Modifier

    val bottom = if (draft.attached || tools.state.encoding) NrSpace.md else NrSpace.none

    Column(modifier.fillMaxWidth().then(size).padding(end = end, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        when {
            draft.review != null -> AttachedReview(tools, full)
            draft.card != null -> AttachedQuote(draft.card, full, navigation,
                tools.remove(BubbleAction.RemoveCard))
            else -> LinkedMedia(tools, full)
        }
    }
}

@Composable
private fun AttachedReview(tools: BubbleTools, full: Boolean) {
    val review = tools.state.draft.review ?: return
    val heading = review.heading(stringResource(R.string.common_novel_label))

    AttachedBook(heading, full, tools.remove(BubbleAction.RemoveReview))

    if (full) review.body?.takeIf(String::isNotBlank)?.let {
        NrText(NrTextRole.Body, it, options = NrTextOptions(color = MaterialTheme.colorScheme.onSurface))
    }
}

@Composable
private fun LinkedMedia(tools: BubbleTools, full: Boolean) {
    val draft = tools.state.draft

    tools.state.bookCard?.let { book ->
        val chapter = if (draft.book?.localNovelId == 0L) BubbleSheet.Book else BubbleSheet.Chapter

        AttachedBook(book, full, { tools.send(BubbleAction.RemoveBook) }, { tools.open(chapter) })
    }

    if (draft.gif != null) AttachedGif(draft.gif, full, tools.remove(BubbleAction.PickGif(null)))
    else if (draft.images.isNotEmpty() || tools.state.encoding) AttachedImages(tools, full)
}

@Composable
private fun AttachedBook(book: HeadingBook, full: Boolean, remove: (() -> Unit)?, chapter: (() -> Unit)? = null) {
    when {
        !full -> AttachmentLine(Attachment.Book(book, chapter), AttachmentPlace.Bubble, remove)
        remove == null -> BookHeading(book, BookPlacement.Post())
        else -> BookHeading(book, BookPlacement.Composer(remove, chapter))
    }
}

@Composable
private fun AttachedQuote(card: DraftCard, full: Boolean, navigation: BubbleNavigation, remove: (() -> Unit)?) {
    val passage = card.passage

    key(card, navigation.printCard) {
        val print: suspend (Int) -> Bitmap? = { navigation.printCard(card, it) }

        if (full) {
            Box(Modifier.fillMaxWidth()) {
                PrintedQuoteCard(passage.original, card.design?.ratio?.toWire(), PostMediaActions(null, card = print))

                if (remove != null) RemoveBadge(stringResource(R.string.feed_remove_card_description), remove)
            }
        } else {
            val quote = attachedQuote(passage.novel, passage.sourceNumber, print)

            AttachmentLine(quote, AttachmentPlace.Bubble, remove)
        }
    }
}

@Composable
private fun AttachedGif(gif: GifResponse, full: Boolean, remove: (() -> Unit)?) {
    if (!full) {
        AttachmentLine(Attachment.Gif(gif.url, gif.previewUrl), AttachmentPlace.Bubble, remove)

        return
    }

    Box(Modifier.fillMaxWidth()) {
        PostGif(gif)

        if (remove != null) RemoveBadge(stringResource(R.string.ui_composer_remove_gif_description), remove)
    }
}

@Composable
private fun AttachedImages(tools: BubbleTools, full: Boolean) {
    val images = tools.state.draft.images
    val remove: ((Int) -> Unit)? = if (tools.state.editing) null else { index ->
        tools.send(BubbleAction.RemoveImage(index))
    }

    if (!full) {
        val previews = buildList<PhotoAttachment?> {
            images.mapTo(this) { it.attachment() }

            if (tools.state.encoding) add(null)
        }

        AttachmentLine(previews, remove, add = tools.photo.takeIf { tools.state.canAddImages })

        return
    }

    val cells = if (tools.state.encoding) images.size + 1 else images.size

    MediaGrid(imagesRatio(images.map { it.width to it.height }), cells) { index, place ->
        if (index == images.size) NrSkeletonBlock(place)
        else Box(place) { AttachedPhoto(images[index].attachment(), index, remove) }
    }
}
