package com.novelrealm.mobile.core.designsystem.button

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.designsystem.theme.largeAction
import com.novelrealm.mobile.core.designsystem.theme.materialColors

/** The height of the compact controls a profile lays on the band under its banner, as X draws them. */
val NrCompactControl = 36.dp

/** The narrowest follow pill of a list, so that « Suivre » and « Abonné » share one width down a column. */
val NrDensePillMinWidth = 88.dp

/** The width every [NrPillSize.Fixed] pill shares, so that a column of person rows ends on one edge. */
val NrFixedPillWidth = 132.dp

private val BAR_SIDE = 18.dp
private const val MAIN_WEIGHT = 1.3f

/**
 * [Compact] sits on a profile's band, [Dense] on a card, [Fixed] at the end of a person row at one width whatever its
 * label, as Instagram lists the readers it suggests. [Bar] stands at the top of a room, where one with an icon keeps
 * the icon alone when its label has no room; [Action] stands at its foot, where its label may take two lines.
 */
enum class NrPillSize(val height: Dp) {
    Compact(NrCompactControl), Dense(32.dp), Fixed(NrCompactControl), Bar(40.dp), Action(NrSize.touch);

    /** Whether the pill reports its own height while its target keeps that of a finger. */
    internal val compactTarget: Boolean get() = this != Compact && this != Action
}

/**
 * [Filled] draws in the page's inverse colours, [Accent] in its primary colour, [Outlined] as a ring, [Ringed] as a
 * stronger ring that still invites, [Muted] as a ring with a quieter label, [Danger] in the error colour for an action
 * that cannot be taken back, [Overlay] as a dark veil with a light label, laid on a picture or a card, [Glass] as a
 * light one over the blurred ground of a dark room.
 */
enum class NrPillStyle(internal val filled: Boolean = false, internal val shape: Shape = NrShape.pill) {
    Filled(true), Accent(true), Outlined, Ringed, AccentRing(shape = NrShape.large), Muted, Danger(true),
    Overlay(true), Glass(true)
}

/**
 * A compact pill: [pressedLabel] replaces the label while a finger holds it, as X turns « Abonné » into
 * « Se désabonner »; [clickLabel] is what a screen reader announces the tap does. [icon] leads the label, in the accent
 * colour on a ring; a pill not [enabled] is dimmed and takes no tap, and one that is [done] takes no tap either but
 * stays as readable as before.
 */
data class NrPillSpec(
    val label: String,
    val style: NrPillStyle = NrPillStyle.Filled,
    val busy: Boolean = false,
    val pressedLabel: String? = null,
    val clickLabel: String? = null,
    val size: NrPillSize = NrPillSize.Compact,
    val icon: ImageVector? = null,
    val enabled: Boolean = true,
    val done: Boolean = false,
) {
    internal val shrinks: Boolean get() = size == NrPillSize.Bar && icon != null

    internal val maxLines: Int get() = when {
        style == NrPillStyle.AccentRing -> Int.MAX_VALUE
        size == NrPillSize.Action -> 2
        else -> 1
    }
}

@Composable
fun NrPillButton(spec: NrPillSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // A list's pill reports its own height to the row while the 48 dp target around it overflows the row's lines.
    val scalable = spec.style == NrPillStyle.AccentRing && LocalDensity.current.fontScale > 1f
    val target = if (spec.size.compactTarget && !scalable) {
        Modifier.compactTouchTarget(spec.size.height).wrapContentSize()
    } else {
        Modifier
    }

    PillSurface(spec, onClick, target.then(modifier))
}

/** One of the two pills of a [NrPillPair]. */
@Immutable
data class NrPairedPill(val spec: NrPillSpec, val onClick: () -> Unit)

/**
 * Two actions at the foot of a room, side by side with the [main] one a little wider, or one over the other when a
 * label would not show whole: a word is never cut in two.
 */
@Composable
fun NrPillPair(other: NrPairedPill, main: NrPairedPill, modifier: Modifier = Modifier) {
    Layout({
        NrPillButton(other.spec, other.onClick)
        NrPillButton(main.spec, main.onClick)
    }, modifier.fillMaxWidth()) { (first, second), constraints ->
        val width = constraints.maxWidth
        val gap = NrSpace.md.roundToPx()
        val narrow = ((width - gap) / (1 + MAIN_WEIGHT)).toInt()
        val wide = width - gap - narrow
        val beside = first.maxIntrinsicWidth(constraints.maxHeight) <= narrow &&
            second.maxIntrinsicWidth(constraints.maxHeight) <= wide

        val start = first.measure(Constraints.fixedWidth(if (beside) narrow else width))
        val end = second.measure(Constraints.fixedWidth(if (beside) wide else width))
        val place = if (beside) IntOffset(narrow + gap, 0) else IntOffset(0, start.height + NrSpace.sm.roundToPx())

        layout(width, maxOf(start.height, place.y + end.height)) {
            start.placeRelative(IntOffset.Zero)
            end.placeRelative(place)
        }
    }
}

@Composable
private fun PillSurface(spec: NrPillSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val (fill, ink) = colors.pillPalette(spec.style)
    val label = spec.pressedLabel?.takeIf { pressed } ?: spec.label

    Surface({ if (!spec.busy) onClick() }, modifier.heightIn(min = spec.size.height).pillSemantics(spec)
        .alpha(if (spec.enabled) 1f else Opacity.disabledInk), enabled = spec.enabled && !spec.done,
        shape = spec.style.shape,
        color = fill, contentColor = ink, border = spec.style.border(colors), interactionSource = interaction) {
        Box(Modifier.pillPadding(spec), contentAlignment = Alignment.Center) {
            PillLabel(spec, label, Modifier.alpha(if (spec.busy) 0f else 1f))

            if (spec.busy) NrProgress(Modifier.size(NrSize.iconCompact), decorative = true)
        }
    }
}

@Composable
private fun Modifier.pillPadding(spec: NrPillSpec): Modifier = when {
    spec.shrinks -> shrinkToIcon()
    spec.size == NrPillSize.Bar -> padding(horizontal = BAR_SIDE)
    spec.style == NrPillStyle.Overlay -> padding(horizontal = NrSpace.md)
    spec.style == NrPillStyle.AccentRing -> {
        val inset = NrSpace.xs + NrSpace.hair

        padding(start = NrSpace.sm + NrSpace.hair, end = NrSpace.md, top = inset, bottom = inset)
    }
    else -> {
        val resize = if (platformMotion().decorated) animateContentSize() else this

        resize.padding(horizontal = NrSpace.lg)
    }
}

/** Give the row only the width of the icon when the label would not fit in the bar. */
private fun Modifier.shrinkToIcon(): Modifier = layout { measurable, constraints ->
    val start = NrSpace.md.roundToPx()
    val whole = measurable.maxIntrinsicWidth(constraints.maxHeight)
    val wanted = start + whole + NrSpace.lg.roundToPx()
    val fits = wanted <= constraints.maxWidth
    val width = if (fits) wanted else NrPillSize.Bar.height.roundToPx()
    val content = measurable.measure(Constraints.fixedWidth(if (fits) whole else NrSize.iconCompact.roundToPx()))

    layout(width, content.height) {
        content.placeRelative(if (fits) start else (width - content.width) / 2, 0)
    }
}

@Composable
private fun PillLabel(spec: NrPillSpec, label: String, modifier: Modifier = Modifier) {
    val room = spec.size == NrPillSize.Bar || spec.size == NrPillSize.Action
    val gap = if (room) NrSpace.sm else NrSpace.xs + NrSpace.hair
    val type = MaterialTheme.typography

    val labelPlace = if (spec.shrinks) modifier.clearAndSetSemantics {} else modifier

    Row(labelPlace, horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically) {
        spec.icon?.let { icon ->
            val outlined = spec.style == NrPillStyle.Outlined
            val tint = if (outlined) MaterialTheme.colorScheme.primary else LocalContentColor.current

            Icon(icon, null, Modifier.size(NrSize.iconCompact), tint = tint)
        }

        Text(label, style = if (spec.size == NrPillSize.Action) type.largeAction else type.labelLarge,
            maxLines = spec.maxLines)
    }
}

@Composable
private fun Modifier.pillSemantics(spec: NrPillSpec): Modifier {
    val busy = stringResource(R.string.kit_button_busy_state)

    return semantics {
        role = Role.Button

        // The label may be cut away with nothing left of it on screen.
        if (spec.shrinks) contentDescription = spec.label

        spec.clickLabel?.let { onClick(label = it, action = null) }

        if (spec.busy) stateDescription = busy
    }
}

@Composable
fun NrOutlinedIconButton(action: NrIconButtonSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme

    Surface(onClick, modifier.semantics { contentDescription = action.description },
        enabled = action.state == NrButtonStatus.Ready, shape = NrShape.circle, color = Color.Transparent,
        contentColor = colors.onBackground, border = BorderStroke(NrLayout.hairline, colors.outline)) {
        Box(Modifier.size(NrSocialGeometry.action), contentAlignment = Alignment.Center) {
            Crossfade(action.icon, animationSpec = platformMotion().effect(), label = "Profile action") {
                Icon(it, null, Modifier.size(NrSize.iconInline + NrSpace.hair))
            }
        }
    }
}

enum class NrMediaPlacement(val diameter: Dp, val inset: Dp, val glyph: Dp) {
    Thumbnail(24.dp, 3.dp, 14.dp),
    Grid(28.dp, 6.dp, 16.dp),
    Card(32.dp, 6.dp, 16.dp),
}

private const val MEDIA_SHADE = 0.62f

/** The touch target stays inside the picture even when the disc hugs its corner. */
@Composable
fun NrMediaButton(icon: NrIconSpec, onClick: () -> Unit, placement: NrMediaPlacement, modifier: Modifier = Modifier) {
    val colors = materialColors()
    val shade = colors.overlay.copy(alpha = MEDIA_SHADE)

    IconButton(onClick, modifier.size(NrSize.touch)) {
        Box(Modifier.size(NrSize.touch).padding(end = placement.inset, top = placement.inset), Alignment.TopEnd) {
            Box(Modifier.size(placement.diameter).background(shade, NrShape.circle), Alignment.Center) {
                NrIcon(icon, tint = colors.onMedia)
            }
        }
    }
}
