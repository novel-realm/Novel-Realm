package com.novelrealm.mobile.core.designsystem.tile

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.designsystem.theme.tileName

private val CORNER = 10.dp
private val SHAPE = RoundedCornerShape(CORNER)
private val LABEL_GAP = 7.dp
private val ICON = 28.dp
private val EDIT_DISC = 26.dp
private val EDIT_INSET = 6.dp
private val STAR_GLYPH = 14.dp
private val STAR_INSET = 5.dp
private val ADD_DISC = 44.dp
private val ADD_GLYPH = 31.dp
private const val EDGE_ALPHA = 0.09f

/**
 * A large tile of an editor: its [picture], or an icon, over its name. The chosen one wears a ring and its name takes
 * the accent. The picture fills the box it is given and is clipped to its corners.
 */
@Composable
fun NrTile(spec: NrTileSpec, events: NrTileEvents, modifier: Modifier = Modifier,
    picture: @Composable BoxScope.() -> Unit = {}) {
    val press = remember { MutableInteractionSource() }

    Column(modifier.tileTouch(spec, events, press), Arrangement.spacedBy(LABEL_GAP), Alignment.CenterHorizontally) {
        TileBox(spec, press) {
            picture()
            spec.icon?.let { TileIcon(it) }
            spec.mark?.let { TileMark(it) }
        }

        TileName(spec.label, spec.chosen == true)
    }
}

@Composable
private fun TileBox(spec: NrTileSpec, press: MutableInteractionSource, content: @Composable BoxScope.() -> Unit) {
    val colors = materialColors()
    val ring = if (spec.chosen == true) colors.accentInk else Color.Transparent

    Box(Modifier.chosenRing(ring, CORNER, NrSpace.hair).size(spec.size)
        .alpha(if (spec.enabled) 1f else Opacity.disabledInk).clip(SHAPE).background(colors.surfaceRaised)
        .innerHairline(colors.onMedia.copy(alpha = EDGE_ALPHA), CORNER).indication(press, ripple()),
        contentAlignment = Alignment.Center, content = content)
}

@Composable
private fun TileIcon(icon: NrTileIcon) {
    val colors = materialColors()

    NrIcon(NrIconSpec(icon.image, size = ICON), tint = if (icon.highlighted) colors.accentInk else colors.inkMuted)
}

@Composable
private fun TileName(name: String, chosen: Boolean) {
    val colors = materialColors()

    NrText(NrTextRole.Meta, name, Modifier.clearAndSetSemantics {}, NrTextOptions(
        if (chosen) colors.accentInk else colors.inkMuted,
        maxLines = 1, fontWeight = if (chosen) FontWeight.Bold else null,
        style = MaterialTheme.typography.tileName))
}

@Composable
private fun Modifier.tileTouch(spec: NrTileSpec, events: NrTileEvents, press: MutableInteractionSource): Modifier {
    val haptics = rememberNrHaptics()

    return combinedClickable(press, indication = null, enabled = spec.enabled,
        role = if (spec.chosen == null) Role.Button else Role.RadioButton,
        onLongClickLabel = events.longClickLabel, onLongClick = events.onLongClick) {
        if (spec.chosen == false) haptics.tick()

        events.onClick()
    }.semantics {
        // The caption can be outside the scroll window while the tile is still in reach.
        text = AnnotatedString(spec.label)
        spec.chosen?.let { selected = it }
        spec.state?.let { stateDescription = it }
    }
}

@Composable
private fun BoxScope.TileMark(mark: NrTileMark) {
    val corner = Modifier.align(Alignment.TopEnd)

    when (mark) {
        NrTileMark.Edit -> MarkDisc(Icons.Outlined.Edit, EDIT_DISC, NrSize.iconMeta, corner.padding(EDIT_INSET))
        NrTileMark.First -> MarkDisc(Icons.Filled.Star, NrSize.iconInline, STAR_GLYPH, corner.padding(STAR_INSET))
        NrTileMark.Add -> {
            Box(Modifier.matchParentSize().background(materialColors().scrim))
            MarkDisc(Icons.Filled.Add, ADD_DISC, ADD_GLYPH)
        }
    }
}

@Composable
private fun MarkDisc(icon: ImageVector, disc: Dp, glyph: Dp, modifier: Modifier = Modifier) {
    val colors = materialColors()

    Box(modifier.size(disc).background(colors.accentFill, NrShape.circle), Alignment.Center) {
        NrIcon(NrIconSpec(icon, size = glyph), tint = colors.onAccentFill)
    }
}
