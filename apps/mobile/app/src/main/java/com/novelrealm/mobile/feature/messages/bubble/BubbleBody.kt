package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import coil3.compose.AsyncImage
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityChapter
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.shape.nrBubbleShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.designsystem.veil.veilOf
import com.novelrealm.mobile.core.ui.gif.AnimatedGif
import com.novelrealm.mobile.core.ui.gif.GifHeartButton
import com.novelrealm.mobile.core.ui.gif.GifRatioCache
import com.novelrealm.mobile.core.ui.gif.GifSource
import com.novelrealm.mobile.core.ui.gif.attachedGif
import com.novelrealm.mobile.core.ui.gif.gifAspectRatio
import com.novelrealm.mobile.core.ui.mention.MentionGestures
import com.novelrealm.mobile.core.ui.mention.MentionStyle
import com.novelrealm.mobile.core.ui.mention.MentionText
import com.novelrealm.mobile.core.ui.mention.MentionedText
import com.novelrealm.mobile.core.ui.mention.asWritten
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.withheld

/** What a message shows: a bubble of text, or, without one, an emoji run, a GIF or a shared card. */
@Composable
internal fun BubbleBody(item: BubbleItem, events: BubbleEvents, controls: BubbleControls) {
    val msg = item.message
    val share = msg.share
    val post = msg.post
    val veil = item.veil

    when {
        msg.removed -> RemovedBubble(item)
        post != null -> PostShareCard(post, Modifier.width(ShareWidth), veil, controls.reveal)
        share != null && veil != null -> HiddenShareCard(share, veil, controls.reveal)
        share != null && msg.kind == MessageKind.QUOTE && !share.quoteText.isNullOrBlank() ->
            events.nav.quoteCard(share, Modifier.width(NrSize.gridMin * 2).clip(MaterialTheme.shapes.large))
        share != null -> ShareCard(share, Modifier.shareGestures(item, events, controls.hold))
        msg.gifUrl != null -> MessageGif(msg, item, events)
        isEmojiOnly(msg.text) -> NrText(NrTextRole.Display, msg.text.orEmpty().trim())
        else -> TextBubble(item, events, controls.hold)
    }
}

@Composable
private fun TextBubble(item: BubbleItem, events: BubbleEvents, hold: () -> Unit) {
    val msg = item.message
    val gestures = MentionGestures(events.nav.onMember, hold.takeIf { item.hasMenu })
    val colors = MaterialTheme.colorScheme
    val fill = if (item.mine) colors.primary else colors.surfaceVariant
    val ink = if (item.mine) colors.onPrimary else colors.onSurface

    Column(Modifier.clip(nrBubbleShape(item.position, item.mine)).background(fill)
        .heightIn(min = NrSize.touch - NrSpace.sm).padding(horizontal = NrSpace.md, vertical = NrSpace.sm)) {
        CompositionLocalProvider(LocalContentColor provides ink) { MessageText(msg, item.mine, gestures) }
    }
}

@Composable
private fun MessageText(msg: DirectMessageResponse, mine: Boolean, gestures: MentionGestures) {
    val style = MaterialTheme.typography.bodyLarge.copy(color = LocalContentColor.current)

    if (msg.mentions.isEmpty()) {
        NrText(NrTextRole.Inherit, msg.text.orEmpty(), options = NrTextOptions(style = style))

        return
    }

    val text = MentionedText(msg.text.orEmpty(), msg.mentions.map { it.asWritten() })
    val scheme = MaterialTheme.colorScheme

    MentionText(text, MentionStyle(style, if (mine) scheme.onPrimary else scheme.primary), gestures = gestures)
}

@Composable
private fun RemovedBubble(item: BubbleItem) {
    val colors = MaterialTheme.colorScheme
    val shape = nrBubbleShape(item.position, item.mine)

    Box(Modifier.clip(shape).border(NrLayout.hairline, colors.outlineVariant, shape)
        .padding(horizontal = NrSpace.md, vertical = NrSpace.sm)) {
        NrText(NrTextRole.Secondary, stringResource(R.string.messages_bubble_removed_message),
            options = NrTextOptions(color = colors.onSurfaceVariant, fontStyle = FontStyle.Italic))
    }
}

@Composable
private fun MessageGif(msg: DirectMessageResponse, item: BubbleItem, events: BubbleEvents) {
    val gif = msg.attachedGif() ?: return
    val url = gif.url
    val known = gifAspectRatio(gif.width, gif.height).takeIf { gif.width > 0 && gif.height > 0 }
    var ratio by remember(url) { mutableFloatStateOf(GifRatioCache.ratioOf(url) ?: known ?: NrLayout.coverRatio) }
    val shape = nrBubbleShape(item.position, item.mine)
    val heart = events.gifFavorites?.heartOf(gif)

    Box(Modifier.widthIn(min = NrSize.gridMin, max = NrSize.gridMin * 2).heightIn(max = NrSize.gridMin * 2)
        .aspectRatio(ratio).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center) {
        if (platformMotion() == NrMotion.Full) {
            AnimatedGif(GifSource(url, gif.previewUrl), contentScale = ContentScale.Fit,
                stillDescription = stringResource(R.string.messages_bubble_gif_description),
                onLoad = { width, height -> ratio = GifRatioCache.record(url, width, height) ?: ratio })
        } else {
            AsyncImage(gif.previewUrl, stringResource(R.string.messages_bubble_gif_description),
                Modifier.matchParentSize(), contentScale = ContentScale.Fit,
                onSuccess = { image ->
                    val size = image.painter.intrinsicSize

                    if (size.isSpecified) ratio = GifRatioCache.record(url, size.width, size.height) ?: ratio
                })
        }

        heart?.let { GifHeartButton(it, materialAppearance().dark, Modifier.align(Alignment.TopEnd)) }
    }
}

/** The veil of the card a message shares, a post or a book, or null while it shows. */
internal val BubbleItem.veil: NrVeilReason?
    get() = message.withheld?.let { withheld ->
        veilOf(withheld, (message.post?.spoiler ?: message.share?.spoiler) == true, mine, revealed)
    }

/** One tap lifts the local mark and requests any text the server withheld. */
internal fun BubbleItem.reveal(events: BubbleEvents, liftMark: () -> Unit) {
    liftMark()

    if (veil == NrVeilReason.Beyond) events.send(ConversationAction.Reveal(message.id))
}

/**
 * A shared book opens on the tap itself: its card waits for no second tap, which would heart the message, and a long
 * press still holds the message.
 */
@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.shareGestures(item: BubbleItem, events: BubbleEvents, hold: () -> Unit) = combinedClickable(
    onLongClick = { if (item.message.id > 0) hold() },
    onClick = { if (item.message.id > 0) tapMessage(item, events) },
)

internal fun tapMessage(item: BubbleItem, events: BubbleEvents) {
    val msg = item.message
    val share = msg.share
    val post = msg.post

    when {
        post != null && !msg.removed -> tapPost(item, post, events)
        share == null || msg.removed -> events.send(ConversationAction.RevealTime(msg.id))
        share.spoilerHidden -> events.send(ConversationAction.Reveal(msg.id))
        msg.kind == MessageKind.QUOTE -> events.send(ConversationAction.Anchor(msg.id))
        else -> openShare(share, events)
    }
}

/** A shared book opens its chapter, or its novel when the share names no chapter. */
private fun openShare(share: MessageShareResponse, events: BubbleEvents) {
    val novel = CommunityNovel(share.novelId, share.novelRef)
    val chapterId = share.chapterId

    if (chapterId == null) events.nav.onNovel(novel) else events.nav.onChapter(CommunityChapter(novel, chapterId,
        share.chapterRef))
}

/**
 * A shared post opens its page, unveiled once its card is; veiled, a tap reveals it; gone, it shows the time as a plain
 * message does.
 */
private fun tapPost(item: BubbleItem, post: MessagePostResponse, events: BubbleEvents) = when {
    !post.available -> events.send(ConversationAction.RevealTime(item.message.id))
    post.spoilerHidden -> events.send(ConversationAction.Reveal(item.message.id))
    else -> events.nav.onPost(post.postId, item.revealed)
}
