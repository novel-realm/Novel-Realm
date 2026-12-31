package com.novelrealm.mobile.core.designsystem.veil

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrToolButton
import com.novelrealm.mobile.core.designsystem.button.NrToolSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.post

private const val SCRIM = 0.9f

enum class NrVeilPlacement { Line, Message, Post }

/**
 * The one veil of the app, one line of text tall, as X marks sensitive content: « Au-delà de votre lecture · Afficher »
 * or « Spoiler · Afficher », in the size of the words around it. In a message only « Afficher » reveals,
 * elsewhere the whole line does.
 */
@Composable
fun NrSpoilerLine(reason: NrVeilReason, onReveal: () -> Unit, modifier: Modifier = Modifier,
    placement: NrVeilPlacement = NrVeilPlacement.Line) {
    val labelOnly = placement == NrVeilPlacement.Message
    val type = MaterialTheme.typography
    val style = if (placement == NrVeilPlacement.Post) type.post else type.bodyMedium
    val label = stringResource(reason.label)
    val colors = MaterialTheme.colorScheme

    val reveal = stringResource(R.string.kit_spoiler_reveal_label)
    val action = Modifier.clickable(onClickLabel = reveal, role = Role.Button, onClick = onReveal)

    // The line keeps the height of a line of text; the clip only rounds the press ripple.
    Row(
        modifier.clip(NrShape.small).then(if (labelOnly) Modifier else action).padding(vertical = NrSpace.hair),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.VisibilityOff, null, Modifier.size(NrSize.iconMeta), tint = colors.onSurfaceVariant)
        // In a narrow tile the label wraps, and « · Afficher » keeps its room.
        Text(label, Modifier.weight(1f, fill = false), style = style.copy(fontStyle = FontStyle.Italic),
            color = colors.onSurfaceVariant)
        Text("·", style = style, color = colors.onSurfaceVariant)
        Text(reveal, if (labelOnly) action else Modifier, style = style.copy(fontWeight = FontWeight.Medium),
            color = colors.primary)
    }
}

/**
 * A veiled attachment or card: a block of its own shape and [fill], the line of the veil in its middle. The caller
 * gives the block its size; a tap anywhere on it reveals.
 */
@Composable
fun NrSpoilerBlock(reason: NrVeilReason, onReveal: () -> Unit, modifier: Modifier = Modifier,
    fill: Color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    Box(modifier.clip(NrShape.medium).background(fill)
        .clickable(onClickLabel = stringResource(R.string.kit_spoiler_reveal_label), role = Role.Button,
            onClick = onReveal),
        contentAlignment = Alignment.Center) {
        NrSpoilerLine(reason, onReveal, Modifier.clip(NrShape.small)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = SCRIM)).padding(horizontal = NrSpace.sm))
    }
}

enum class NrSpoilerStyle { Icon, Labelled, Comment }

@Composable
fun NrSpoilerToggle(spoiler: Boolean, modifier: Modifier = Modifier, style: NrSpoilerStyle = NrSpoilerStyle.Icon,
    onToggle: (() -> Unit)?) {
    val enabled = onToggle != null
    val toggle = onToggle ?: {}
    val visible = style == NrSpoilerStyle.Comment && !spoiler
    val icon = if (visible) Icons.Outlined.Visibility else Icons.Filled.VisibilityOff

    if (style == NrSpoilerStyle.Labelled) {
        NrToolButton(NrToolSpec(stringResource(R.string.common_spoiler_label), icon, enabled = enabled,
            checked = spoiler), toggle, modifier)
    } else {
        val label = when {
            !enabled -> R.string.common_spoiler_label
            spoiler -> R.string.kit_spoiler_remove_description
            else -> R.string.kit_spoiler_mark_description
        }

        val state = if (enabled) NrButtonStatus.Ready else NrButtonStatus.Disabled

        NrIconButton(NrIconButtonSpec(stringResource(label), icon, state = state, checked = spoiler,
            highlighted = spoiler), toggle, modifier)
    }
}
