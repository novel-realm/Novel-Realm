package com.novelrealm.mobile.feature.profile.quotes.grid

import android.graphics.Bitmap
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.excerpt.onRunningLines
import com.novelrealm.mobile.core.designsystem.gesture.NrPressActions
import com.novelrealm.mobile.core.designsystem.gesture.nrPress
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.lift.NrLiftState
import com.novelrealm.mobile.core.designsystem.lift.NrLiftTarget
import com.novelrealm.mobile.core.designsystem.lift.nrLift
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerBlock
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.feature.profile.paging.ProfileRevealError
import com.novelrealm.mobile.feature.profile.quotes.panel.QuoteTile

private const val TILE_MAX_WIDTH = 540
private const val SELECTED_ALPHA = 0.55f
private const val FALLBACK_LINES = 6

/**
 * How a tile is shown: its [card], picked in a selection, pinned, first of the grid with its pin, or behind a [veil],
 * with why its last reveal failed.
 */
internal data class TileLook(
    val card: QuoteCard,
    val selected: Boolean = false,
    val pinned: Boolean = false,
    val veil: NrVeilReason? = null,
    val revealError: ApiResult.Error? = null,
)

/** The lift of a tile of the owner: the screen's lifted state and what the tile answers. */
internal data class TileLift(val state: NrLiftState, val target: NrLiftTarget)

/** A tile of the owner lifts on a long press; [lift] is null for a visitor and during a selection, where it taps. */
internal data class TileEvents(
    val onPrint: (Int) -> Unit,
    val onForget: () -> Unit,
    val onClick: () -> Unit,
    val lift: TileLift?,
)

/** One quote of the grid as its printed card; a skeleton of the same shape while it prints. */
@Composable
internal fun QuoteCardTile(tile: QuoteTile, look: TileLook, events: TileEvents, modifier: Modifier = Modifier) {
    val forget by rememberUpdatedState(events.onForget)
    val label = tile.passage.reference.resolve()
    val openLabel = stringResource(R.string.common_open_quote)

    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(NrSocialGeometry.QUOTE_RATIO)
        .clip(NrShape.medium).semantics { selected = look.selected }
        .then(events.lift?.let { Modifier.nrLift(it.state, it.target) }
            ?: Modifier.nrPress(NrPressActions(openLabel, events.onClick, "", null)))) {
        val width = constraints.maxWidth.coerceAtMost(TILE_MAX_WIDTH)
        val half = maxHeight / 2

        // Keyed on the whole tile: a quote prints once its reveal brings the words it came without.
        SideEffect(tile, width) { events.onPrint(width) }
        DisposableEffect(tile.key) { onDispose { forget() } }

        when (val veil = look.veil) {
            null -> PrintedQuote(tile, look.card, label)
            // The reason takes room of its own under the veil, half the tile at most in a large font.
            else -> Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)) {
                NrSpoilerBlock(veil, events.onClick, Modifier.fillMaxWidth().weight(1f))
                ProfileRevealError(look.revealError, Modifier.heightIn(max = half).padding(NrSpace.sm),
                    NrTextRole.Meta)
            }
        }

        TileMarks(tile, look)
    }
}

/** A tile while the first page of the grid loads: a card of the same shape, with nothing on it yet. */
@Composable
internal fun QuoteTileSkeleton(modifier: Modifier = Modifier) {
    NrSkeletonBlock(modifier.fillMaxWidth().aspectRatio(NrSocialGeometry.QUOTE_RATIO).clip(NrShape.medium))
}

/** What the tile shows of its card: the bitmap, or nothing yet, or its text when it could not be printed. */
internal data class QuoteCard(val bitmap: Bitmap?, val unprinted: Boolean)

@Composable
private fun PrintedQuote(tile: QuoteTile, card: QuoteCard, label: String) {
    val motion = materialAppearance().motion

    if (motion == NrMotion.Full) {
        Crossfade(card.bitmap, label = stringResource(R.string.profile_quote_card_description)) { bitmap ->
            QuoteFace(tile, card.copy(bitmap = bitmap), label)
        }
    } else {
        QuoteFace(tile, card, label)
    }
}

/** The card of a tile as its lifted copy shows it, the size the lift gives it, with its pin or its globe. */
@Composable
internal fun LiftedQuote(tile: QuoteTile, look: TileLook) {
    Box {
        QuoteFace(tile, look.card, tile.passage.reference.resolve())
        TileMarks(tile, look)
    }
}

@Composable
private fun QuoteFace(tile: QuoteTile, card: QuoteCard, label: String) {
    val bitmap = card.bitmap

    when {
        bitmap != null -> Image(bitmap.asImageBitmap(), stringResource(R.string.profile_quote_image_description,
            tile.passage.original, label), Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop)
        card.unprinted -> TextQuote(tile, label)
        else -> NrSkeletonBlock(Modifier.fillMaxSize())
    }
}

@Composable
private fun TextQuote(tile: QuoteTile, label: String) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(NrSpace.md)
        .semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.SpaceBetween) {
        NrText(NrTextRole.Secondary, stringResource(R.string.profile_quote_text,
            tile.passage.original.onRunningLines()),
            options = NrTextOptions(fontStyle = FontStyle.Italic, maxLines = FALLBACK_LINES,
                overflow = TextOverflow.Ellipsis))
        NrText(NrTextRole.Meta, label)
    }
}

/**
 * The pin of the pinned card, the globe of a published quote in All, the crossed eye of a quote marked as a
 * spoiler, the check of a selected one. The moderation notice stays below the badges.
 */
@Composable
private fun TileMarks(tile: QuoteTile, look: TileLook) {
    Box(Modifier.fillMaxSize()) {
        if (look.selected) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = SELECTED_ALPHA)))
            NrIcon(NrIconSpec(Icons.Filled.CheckCircle, null), Modifier.align(Alignment.TopEnd).padding(NrSpace.sm)
                .size(NrSize.iconAction), tint = MaterialTheme.colorScheme.primary)
        }

        QuotePublicationBadge(tile, look.pinned, Modifier.align(Alignment.TopStart))

        if (tile.spoiler && look.veil == null && !look.selected) {
            TileBadge(Icons.Outlined.VisibilityOff, stringResource(R.string.profile_quote_spoiler_label),
                Modifier.align(Alignment.TopEnd))
        }

        if (tile.takenDown) {
            val colors = MaterialTheme.colorScheme
            val badges = NrSize.iconAction + NrSpace.xs + NrSpace.sm * 2

            NrText(NrTextRole.Meta, stringResource(R.string.feed_post_moderated_message),
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(top = badges)
                    .background(colors.surfaceContainerHigh).padding(NrSpace.sm),
                NrTextOptions(color = colors.onSurface, overflow = TextOverflow.Ellipsis))
        }
    }
}

@Composable
private fun QuotePublicationBadge(tile: QuoteTile, pinned: Boolean, modifier: Modifier = Modifier) {
    when {
        pinned -> TileBadge(Icons.Filled.PushPin, stringResource(R.string.profile_quote_pinned_label), modifier)
        tile.saved && tile.postId != null ->
            TileBadge(Icons.Outlined.Public, stringResource(R.string.profile_quote_published_label), modifier)
    }
}

@Composable
private fun TileBadge(icon: ImageVector, description: String, modifier: Modifier = Modifier) {
    Box(modifier.padding(NrSpace.sm).size(NrSize.iconAction + NrSpace.xs).clip(NrShape.circle)
        .background(NrPigment.black.copy(alpha = NrSharedTokens.Opacity.scrim)), contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(icon, description), Modifier.size(NrSize.iconMeta), tint = NrSharedTokens.Dark.onMedia)
    }
}
