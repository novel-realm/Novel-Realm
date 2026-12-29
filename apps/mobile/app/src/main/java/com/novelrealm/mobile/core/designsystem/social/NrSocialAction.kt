package com.novelrealm.mobile.core.designsystem.social

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.novelrealm.mobile.core.designsystem.count.compactCount
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.designsystem.tonal.contrastOf

private const val COUNT_CONTRAST = 4.5
private const val REPLY_INK = 0.68f

internal enum class NrActionPlacement(val icon: Dp, val gap: Dp, val role: NrTextRole) {
    Post(NrSize.iconInline, NrSocialGeometry.countGap, NrTextRole.PostMeta),
    Reply(NrSize.iconCompact, NrSocialGeometry.replyCountGap, NrTextRole.Meta),
}

@Immutable
internal data class NrHeartSpec(val liked: Boolean, val count: Long, val bursts: Int = 0)

@Immutable
internal data class ActionLook(val placement: NrActionPlacement, val label: String, val tint: Color, val count: Long)

@Composable
internal fun NrActionPlacement.NrSocialAction(icon: ImageVector, label: String, count: Long, onClick: () -> Unit) {
    val look = ActionLook(this, label, idleInk(), count)
    val press = remember { MutableInteractionSource() }

    SocialAction(look, press, Modifier.clickable(press, indication = null, role = Role.Button, onClick = onClick)) {
        NrIcon(NrIconSpec(icon, size = this@NrSocialAction.icon), tint = look.tint)
    }
}

@Composable
internal fun NrActionPlacement.idleInk(): Color {
    val owner = materialAppearance()

    return remember(owner, this) {
        val colors = owner.colors
        val muted = if (this == NrActionPlacement.Reply) colors.ink.copy(alpha = REPLY_INK) else colors.inkMuted

        muted.takeIf { owner.legible(it) } ?: colors.inkMuted.takeIf { owner.legible(it) } ?: colors.ink
    }
}

internal fun NrAppearance.legible(tint: Color): Boolean =
    contrastOf(tint.compositeOver(colors.canvas).toArgb(), colors.canvas.toArgb()) >= COUNT_CONTRAST

@Composable
internal fun SocialAction(look: ActionLook, press: InteractionSource, modifier: Modifier = Modifier,
    glyph: @Composable () -> Unit) {
    val style = look.placement
    val compact = style == NrActionPlacement.Reply
    val padding = if (compact) NrSpace.md else (NrSize.touch - style.icon) / 2
    val target = if (compact) Modifier.compactTouchTarget(NrSocialGeometry.compactAction) else Modifier
    val frame = target.then(modifier).semantics { contentDescription = look.label }
        .sizeIn(minWidth = NrSize.touch, minHeight = NrSize.touch)

    Box(frame, propagateMinConstraints = true) {
        PressShape(style, press)

        FlowRow(Modifier.padding(start = padding, end = if (compact) padding else NrSpace.none),
            itemVerticalAlignment = Alignment.CenterVertically, verticalArrangement = Arrangement.Center,
            horizontalArrangement = Arrangement.spacedBy(style.gap, if (compact) Alignment.CenterHorizontally
                else Alignment.Start)) {
            glyph()
            ActionCount(look)
        }
    }
}

@Composable
private fun ActionCount(look: ActionLook) {
    if (look.count <= 0) return

    val full = Modifier.semantics { contentDescription = look.count.toString() }

    NrText(look.placement.role, compactCount(look.count), full, NrTextOptions(color = look.tint, maxLines = 1))
}

/** What a press paints, clipped apart from the content: the big heart of a double tap comes out of the target. */
@Composable
private fun BoxScope.PressShape(placement: NrActionPlacement, press: InteractionSource) {
    val compact = placement == NrActionPlacement.Reply
    val inset = if (compact) (NrSize.touch - NrSocialGeometry.compactAction) / 2 else NrSpace.none

    Box(Modifier.matchParentSize().padding(vertical = inset)
        .clip(if (compact) NrShape.pill else NrShape.medium)
        .indication(press, LocalIndication.current))
}
