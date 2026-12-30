package com.novelrealm.mobile.feature.messages.bubble

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import coil3.compose.AsyncImage
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.shape.nrBubbleShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerLine
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.ui.activity.PostMediaActions
import com.novelrealm.mobile.core.data.card.shown.ShownCard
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
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.cardVeil
import com.novelrealm.mobile.feature.messages.conversation.messageVeil
import com.novelrealm.mobile.feature.messages.sharing.CardDisplay
import com.novelrealm.mobile.feature.messages.sharing.MessageAttachment

@Composable
internal fun BubbleBody(item: BubbleItem, events: BubbleEvents, controls: BubbleControls) {
    val msg = item.message
    val card = msg.share?.let { SendItem.Share(it, item.print) } ?: msg.post?.let { SendItem.Post(it) }
    val show = item.veil == null

    when {
        msg.removed -> RemovedBubble(item)
        card != null -> AttachedBubble(item, events, controls, card)
        !show -> BubbleFrame(item) { BubbleWords(item, events, controls) }
        msg.gifUrl != null && msg.text.isNullOrBlank() -> MessageGif(msg, item, events)
        msg.gifUrl != null -> BubbleFrame(item, Modifier.width(NrSocialGeometry.messageCardWidth)) {
            Box(Modifier.fillMaxWidth().padding(NrSpace.xs), Alignment.Center) { MessageGif(msg, item, events) }
            BubbleWords(item, events, controls)
        }
        isEmojiOnly(msg.text) -> NrText(NrTextRole.Display, msg.text.orEmpty().trim())
        else -> BubbleFrame(item) { BubbleWords(item, events, controls) }
    }
}

@Composable
private fun AttachedBubble(item: BubbleItem, events: BubbleEvents, controls: BubbleControls, card: SendItem) {
    val withWords = !item.message.text.isNullOrBlank()
    val reason = item.message.cardVeil(item.mine, item.revealed)
    val inside = !withWords || item.veil == null
    val open = item.message.post?.post?.let(ShownCard::of)?.let { shown -> { _: Int -> events.nav.onCard(shown) } }
    val display = CardDisplay(events.nav.cards, reason, controls.reveal.takeIf { inside },
        post = PostMediaActions(open, controls.hold))
    val width = Modifier.width(NrSocialGeometry.messageCardWidth)
    val gestures = if (reason == null && item.message.id > 0) {
        val keyboard = LocalSoftwareKeyboardController.current

        Modifier.combinedClickable(onLongClick = controls.hold) {
            if (item.message.post?.available != false) keyboard?.hide()

            tapMessage(item, events)
        }
    } else Modifier

    if (withWords) {
        BubbleFrame(item, width) {
            MessageAttachment(card, display, Modifier.padding(start = NrSpace.xs, top = NrSpace.xs,
                end = NrSpace.xs).then(gestures))
            BubbleWords(item, events, controls)
        }
    } else MessageAttachment(card, display, width.then(gestures))
}

@Composable
private fun BubbleFrame(item: BubbleItem, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill = if (item.mine) colors.primary else colors.surfaceVariant

    Column(modifier.clip(nrBubbleShape(item.position, item.mine)).background(fill)) { content() }
}

@Composable
private fun BubbleWords(item: BubbleItem, events: BubbleEvents, controls: BubbleControls) {
    val gestures = MentionGestures(events.nav.onMember, controls.hold.takeIf { item.hasMenu })
    val colors = MaterialTheme.colorScheme
    val ink = if (item.mine) colors.onPrimary else colors.onSurface
    val veil = item.veil

    Box(Modifier.heightIn(min = NrSize.touch - NrSpace.sm).padding(horizontal = NrSpace.md, vertical = NrSpace.sm)) {
        if (veil != null) NrSpoilerLine(veil, controls.reveal)
        else CompositionLocalProvider(LocalContentColor provides ink) { MessageText(item.message, item.mine, gestures) }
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
    get() = message.messageVeil(mine, revealed)

internal fun tapMessage(item: BubbleItem, events: BubbleEvents) {
    val msg = item.message
    val share = msg.share
    val post = msg.post

    when {
        post != null && !msg.removed -> tapPost(item, post, events)
        share == null || msg.removed -> events.send(ConversationAction.RevealTime(msg.id))
        item.veil != null -> events.send(ConversationAction.Reveal(msg.id))
        msg.kind == MessageKind.QUOTE -> ShownCard.of(msg, item.peer.takeUnless { item.mine })?.let(events.nav.onCard)
        else -> events.nav.onNovel(CommunityNovel(share.novelId, share.novelRef))
    }
}

/**
 * A shared post opens its page, unveiled once its card is; veiled, a tap reveals it; gone, it shows the time as a plain
 * message does.
 */
private fun tapPost(item: BubbleItem, post: MessagePostResponse, events: BubbleEvents) = when {
    !post.available -> events.send(ConversationAction.RevealTime(item.message.id))
    item.message.cardVeil(item.mine, item.revealed) != null -> events.send(ConversationAction.Reveal(item.message.id))
    else -> events.nav.onPost(post.postId, item.revealed)
}
