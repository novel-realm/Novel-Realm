package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.avatar.identity
import com.novelrealm.mobile.core.ui.bookcard.BookCardFrame
import com.novelrealm.mobile.core.ui.bookcard.BookHeading
import com.novelrealm.mobile.core.ui.bookcard.BookPlacement
import com.novelrealm.mobile.core.ui.bookcard.HeadingBook
import com.novelrealm.mobile.core.ui.bookcard.heading
import com.novelrealm.mobile.core.ui.card.picture.CardFace
import com.novelrealm.mobile.core.ui.card.picture.CardPicture
import com.novelrealm.mobile.core.ui.gif.attachedGif
import com.novelrealm.mobile.core.ui.mention.MentionGestures
import com.novelrealm.mobile.core.ui.mention.MentionedText
import com.novelrealm.mobile.core.ui.postcaption.Caption
import com.novelrealm.mobile.core.ui.postcaption.PostText

@Composable
fun PostModerationLabel(post: SocialPostResponse, modifier: Modifier = Modifier) {
    if (post.mine && post.takenDown && !post.deleted) {
        NrText(NrTextRole.Secondary, stringResource(R.string.feed_post_moderated_message), modifier)
    }
}

@Composable
fun PostDeletionLabel(post: SocialPostResponse, modifier: Modifier = Modifier) {
    val label = when {
        !post.attachmentDeleted -> R.string.feed_post_deleted_message
        post.kind == SocialPostKind.QUOTE -> R.string.profile_quote_removed_message
        else -> R.string.feed_review_deleted_message
    }

    NrText(NrTextRole.Secondary, stringResource(label), modifier)
}

@Composable
internal fun SocialPostResponse.rememberArticleHeading(reason: NrVeilReason?): HeadingBook? {
    val book = articleBook(reason) ?: return null
    val rating = (content?.rating ?: veil?.rating).takeUnless { attachmentDeleted }

    return remember(book, reason, rating) { book.heading(reason, rating) }
}

@Composable
fun PostBookCard(post: SocialPostResponse, veil: NrVeilReason?, open: () -> Unit, modifier: Modifier = Modifier) {
    val heading = post.rememberArticleHeading(veil) ?: return

    BookCardFrame(modifier.fillMaxWidth(), NrSpace.sm, open) {
        BookHeading(heading, BookPlacement.Inline)
    }
}

data class PostDisplay(val post: SocialPostResponse, val card: CardFace?)

@Composable
fun PostBody(display: PostDisplay, events: PostMediaActions) {
    val post = display.post

    if (post.deleted) return

    PostWords(post, events, PostFormat.Activity)
    PostAttachment(display, events, PostFormat.Activity)
}

@Composable
internal fun PostAttachment(display: PostDisplay, events: PostMediaActions, format: PostFormat,
    modifier: Modifier = Modifier) {
    val post = display.post
    val content = post.content ?: return
    val gap = when {
        format != PostFormat.Activity && post.kind == SocialPostKind.REVIEW -> NrSpace.md
        format != PostFormat.Activity -> NrLayout.resultPadding
        content.text == null -> NrSpace.none
        else -> NrSpace.sm
    }

    val inset = modifier.padding(top = gap)

    when {
        post.attachmentDeleted -> PostDeletionLabel(post, inset)
        post.kind == SocialPostKind.REVIEW -> content.reviewText?.let {
            PostText(Caption(MentionedText(it, emptyList())), format, inset)
        }

        post.kind == SocialPostKind.QUOTE -> display.card?.let { PostCard(it, post, events, inset) }
        content.gif != null -> PostGif(content.gif.attachedGif(), inset)
        content.photos.isNotEmpty() -> PostImages(content.photos, events, format, inset)
    }
}

@Composable
internal fun PostWords(post: SocialPostResponse, events: PostMediaActions, format: PostFormat,
    modifier: Modifier = Modifier) {
    val content = post.content ?: return
    val body = content.text ?: return

    // A post in a message is one target: its mentions are coloured and open nothing by themselves.
    val gestures = MentionGestures(events.member, events.menu).takeUnless { format == PostFormat.Message }
    val caption = Caption(MentionedText(body, content.mentions), gestures,
        selectable = !post.mine || events.menu == null)

    PostText(caption, format, modifier)
}

@Composable
private fun PostCard(card: CardFace, post: SocialPostResponse, events: PostMediaActions,
    modifier: Modifier = Modifier) {
    val tap = Modifier.mediaTap(stringResource(R.string.ui_card_open_description), events, 0)

    CardPicture(card, modifier.fillMaxWidth().clip(NrShape.medium).then(tap), post.author.identity.pseudo)
}
