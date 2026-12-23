package com.novelrealm.mobile.core.ui.activity

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.CardRatio
import com.novelrealm.client.model.SocialPostKind
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.theme.post
import com.novelrealm.mobile.core.designsystem.theme.postFocus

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

/**
 * The words of a post, then what it carries: the card of a quote, the text of a review, or its images. [focused] is the
 * post a page is about: its words in the larger size and never cut, its media across the page.
 */
@Composable
fun PostBody(post: SocialPostResponse, events: PostMediaActions, focused: Boolean = false) {
    val content = post.content ?: return
    val words = post.words()
    val space = if (focused) NrSpace.md else NrSpace.sm
    val media = if (words.isEmpty()) Modifier else Modifier.padding(top = space)

    words.forEachIndexed { index, text ->
        PostText(text, focused, if (index == 0) Modifier else Modifier.padding(top = NrSpace.sm))
    }

    when {
        post.attachmentDeleted -> PostDeletionLabel(post, media)
        post.kind == SocialPostKind.QUOTE -> PostCard(post, events, focused, media)
        content.media.isNotEmpty() -> PostImages(content.media, events, media)
    }
}

private fun SocialPostResponse.words(): List<String> {
    val review = content?.reviewText.takeIf { kind == SocialPostKind.REVIEW && !attachmentDeleted }

    return listOfNotNull(content?.text, review)
}

/** At most eight lines in a timeline, then « Afficher plus » shows the rest in place; a page shows it whole. */
@Composable
private fun PostText(text: String, focused: Boolean, modifier: Modifier = Modifier) {
    var expanded by rememberSaveable(text) { mutableStateOf(focused) }
    var overflows by remember(text) { mutableStateOf(false) }
    val type = MaterialTheme.typography
    val colors = materialAppearance().colors

    Column(modifier) {
        NrText(NrTextRole.Inherit, text,
            options = NrTextOptions(color = colors.ink, style = if (focused) type.postFocus else type.post,
                maxLines = if (expanded) Int.MAX_VALUE else MAX_LINES, overflow = TextOverflow.Ellipsis,
                onTextLayout = { overflows = it.hasVisualOverflow }))

        if (overflows && !expanded) {
            NrText(NrTextRole.Post, stringResource(R.string.ui_post_show_more_label),
                Modifier.padding(top = NrSpace.hair).clip(NrShape.small)
                    .clickable(onClickLabel = stringResource(R.string.ui_post_expand_description)) { expanded = true },
                NrTextOptions(color = colors.accentInk))
        }
    }
}

/**
 * The card of a quote as La Forge prints it from its author's design, at the design's ratio, start-aligned and at most
 * [MAX_CARD] tall in a timeline, so that a card never takes more than half a screen, or [MAX_FOCUSED_CARD] on its page.
 * Its box has its size before it prints, so nothing moves: a skeleton while it prints, a broken image where it could
 * not. A tap opens it in the viewer.
 */
@Composable
private fun PostCard(post: SocialPostResponse, events: PostMediaActions, focused: Boolean,
    modifier: Modifier = Modifier) {
    val quoted = post.content?.quotedText.orEmpty()
    val ratio = cardRatio(post.content?.card?.design?.ratio)
    val colors = materialAppearance().colors

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val height = minOf(maxWidth / ratio, if (focused) MAX_FOCUSED_CARD else MAX_CARD)
        val width = with(LocalDensity.current) { (height * ratio).roundToPx() }.coerceAtMost(MAX_CARD_PX)
        val printed by key(post.author) {
            produceState<CardPrint>(CardPrint.Printing, post.id, quoted, width, post.content?.card) {
                value = events.card?.invoke(width)?.let { CardPrint.Printed(it.asImageBitmap()) } ?: CardPrint.Failed
            }
        }

        val box = Modifier.height(height).aspectRatio(ratio).clip(NrShape.medium)
            .border(NrLayout.hairline, colors.outline, NrShape.medium)
            .mediaTap(stringResource(R.string.ui_card_open_description), events) { events.media(0) }

        when (val print = printed) {
            CardPrint.Printing -> NrSkeletonBlock(box)
            CardPrint.Failed -> Box(box.background(colors.surfaceSubtle), Alignment.Center) {
                NrIcon(NrIconSpec(Icons.Outlined.BrokenImage,
                        stringResource(R.string.ui_card_unavailable_description)),
                    Modifier.size(NrSize.iconAction))
            }
            is CardPrint.Printed -> Image(print.image, stringResource(R.string.ui_card_quote_description, quoted), box,
                contentScale = ContentScale.Crop)
        }
    }
}

private sealed interface CardPrint {
    data object Printing : CardPrint
    data object Failed : CardPrint
    data class Printed(val image: ImageBitmap) : CardPrint
}

/** The ratio of a card's design, 4:5 when the post has none. */
fun cardRatio(ratio: CardRatio?): Float = when (ratio) {
    CardRatio.STORY -> STORY_RATIO
    CardRatio.SQUARE -> 1f
    else -> CARD_RATIO
}

private const val MAX_LINES = 8
private const val MAX_CARD_PX = 1080
private val MAX_CARD: Dp = NrSocialGeometry.previewWidth
private val MAX_FOCUSED_CARD: Dp = NrSocialGeometry.focusedWidth

/** The ratio of La Forge's default card, 4:5. */
internal const val CARD_RATIO = 4f / 5f
private const val STORY_RATIO = 9f / 16f
