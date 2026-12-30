package com.novelrealm.mobile.feature.profile.quotes.grid

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.shown.face
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.gesture.NrPressActions
import com.novelrealm.mobile.core.designsystem.gesture.nrPress
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.lift.NrLiftState
import com.novelrealm.mobile.core.designsystem.lift.NrLiftTarget
import com.novelrealm.mobile.core.designsystem.lift.nrLift
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens
import com.novelrealm.mobile.core.designsystem.veil.NrSpoilerBlock
import com.novelrealm.mobile.core.designsystem.veil.NrVeilReason
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.card.picture.CardPicture
import com.novelrealm.mobile.feature.profile.paging.ProfileRevealError
import com.novelrealm.mobile.feature.profile.quotes.panel.QuoteTile

private const val SELECTED_ALPHA = 0.55f

/**
 * How a tile is shown: picked in a selection, pinned, first of the grid with its pin, or behind a [veil], with why its
 * last reveal failed.
 */
internal data class TileLook(
    val selected: Boolean = false,
    val pinned: Boolean = false,
    val veil: NrVeilReason? = null,
    val revealError: ApiResult.Error? = null,
)

/** The lift of a tile of the owner: the screen's lifted state and what the tile answers. */
internal data class TileLift(val state: NrLiftState, val target: NrLiftTarget)

/** A tile of the owner lifts on a long press; [lift] is null for a visitor and during a selection, where it taps. */
internal data class TileEvents(
    val onClick: () -> Unit,
    val lift: TileLift?,
)

/** One quote of the grid as its card, whose picture is not even asked for behind a veil. */
@Composable
internal fun QuoteCardTile(tile: QuoteTile, look: TileLook, events: TileEvents, modifier: Modifier = Modifier) {
    val openLabel = stringResource(R.string.common_open_quote)

    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(NrSocialGeometry.QUOTE_RATIO)
        .clip(NrShape.medium).semantics { selected = look.selected }
        .then(events.lift?.let { Modifier.nrLift(it.state, it.target) }
            ?: Modifier.nrPress(NrPressActions(openLabel, events.onClick, "", null)))) {
        val half = maxHeight / 2

        when (val veil = look.veil) {
            null -> QuoteFace(tile)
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

/** Every tile has the same shape, whatever the format of its card. */
@Composable
private fun QuoteFace(tile: QuoteTile) =
    CardPicture(tile.source.face, Modifier.fillMaxSize(), ratio = NrSocialGeometry.QUOTE_RATIO)

/** A tile while the first page of the grid loads: a card of the same shape, with nothing on it yet. */
@Composable
internal fun QuoteTileSkeleton(modifier: Modifier = Modifier) {
    NrSkeletonBlock(modifier.fillMaxWidth().aspectRatio(NrSocialGeometry.QUOTE_RATIO).clip(NrShape.medium))
}

/** The card of a tile as its lifted copy shows it, the size the lift gives it, with its pin or its globe. */
@Composable
internal fun LiftedQuote(tile: QuoteTile, look: TileLook) {
    Box {
        QuoteFace(tile)
        TileMarks(tile, look)
    }
}

/** What a tile says over its card, in the corner its words leave free, above the notice of a moderated post. */
@Composable
private fun TileMarks(tile: QuoteTile, look: TileLook) {
    Box(Modifier.fillMaxSize()) {
        if (look.selected) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface.copy(alpha = SELECTED_ALPHA)))
        }

        Column(Modifier.align(Alignment.BottomEnd), horizontalAlignment = Alignment.End) {
            TileBadges(tile, look, Modifier.padding(NrSpace.sm))

            if (tile.takenDown) {
                val colors = MaterialTheme.colorScheme

                NrText(NrTextRole.Meta, stringResource(R.string.feed_post_moderated_message),
                    Modifier.weight(1f, fill = false).fillMaxWidth().background(colors.surfaceContainerHigh)
                        .padding(NrSpace.sm),
                    NrTextOptions(color = colors.onSurface, overflow = TextOverflow.Ellipsis))
            }
        }
    }
}

/**
 * The pin of the pinned card, the globe of a published quote in All, the crossed eye of a quote marked as a
 * spoiler, the check of a selected one.
 */
@Composable
private fun TileBadges(tile: QuoteTile, look: TileLook, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(NrSpace.xs)) {
        QuotePublicationBadge(tile, look.pinned)

        if (look.selected) {
            NrIcon(NrIconSpec(Icons.Filled.CheckCircle, null), Modifier.size(NrSize.iconAction),
                tint = MaterialTheme.colorScheme.primary)
        } else if (tile.spoiler && look.veil == null) {
            TileBadge(Icons.Outlined.VisibilityOff, stringResource(R.string.profile_quote_spoiler_label))
        }
    }
}

@Composable
private fun QuotePublicationBadge(tile: QuoteTile, pinned: Boolean) {
    when {
        pinned -> TileBadge(Icons.Filled.PushPin, stringResource(R.string.profile_quote_pinned_label))
        tile.saved && tile.postId != null ->
            TileBadge(Icons.Outlined.Public, stringResource(R.string.profile_quote_published_label))
    }
}

@Composable
private fun TileBadge(icon: ImageVector, description: String) {
    Box(Modifier.size(NrSize.iconAction + NrSpace.xs).clip(NrShape.circle)
        .background(NrPigment.black.copy(alpha = NrSharedTokens.Opacity.scrim)), contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(icon, description), Modifier.size(NrSize.iconMeta), tint = NrSharedTokens.Dark.onMedia)
    }
}
