package com.novelrealm.mobile.core.designsystem.jumptolatest

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.badge.NrBadgeSpec
import com.novelrealm.mobile.core.designsystem.badge.display
import com.novelrealm.mobile.core.designsystem.button.NrCompactControl
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

private const val HIDDEN_SCALE = 0.8f

/** The label of the jump button: the count of new messages, capped, or nothing when there is none. */
internal fun jumpCount(newCount: Int): String? = NrBadgeSpec.Count(newCount.toLong()).display()

/** What TalkBack says of the jump button, singular for one new message. */
internal fun jumpDescription(newCount: Int): UiText = when (val count = jumpCount(newCount)) {
    null -> UiText.Resource(R.string.kit_jump_latest_description)
    else -> UiText.Plural(R.plurals.kit_jump_message_count, newCount, listOf(count))
}

/** The round arrow back to the newest message of a chat, which grows into a pill counting what arrived meanwhile. */
@Composable
fun NrJumpToLatest(newCount: Int, visible: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberNrHaptics()
    val motion = materialAppearance().motion
    val spec = tween<Float>(if (motion == NrMotion.Instant) 0 else Duration.normal)
    val scale = motion == NrMotion.Full
    val count = jumpCount(newCount)
    val description = jumpDescription(newCount).resolve()

    val enter = fadeIn(spec) + if (scale) scaleIn(spec, HIDDEN_SCALE) else EnterTransition.None
    val exit = fadeOut(spec) + if (scale) scaleOut(spec, HIDDEN_SCALE) else ExitTransition.None

    AnimatedVisibility(visible, modifier, enter, exit) {
        val colors = MaterialTheme.colorScheme

        Surface({
            haptics.tick()
            onClick()
        }, Modifier.semantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        }, shape = NrShape.pill, color = colors.surfaceContainerHigh, contentColor = colors.onSurface,
            shadowElevation = NrElevation.bar, border = BorderStroke(NrLayout.hairline, colors.outlineVariant)) {
            Row(Modifier.animateContentSize().heightIn(min = NrCompactControl).widthIn(min = NrCompactControl)
                .clearAndSetSemantics {}.padding(horizontal = if (count == null) NrSpace.none else NrSpace.md),
                Arrangement.spacedBy(NrSpace.xs, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Icon(Icons.Outlined.ArrowDownward, null, Modifier.size(NrSize.iconInline))
                count?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}
