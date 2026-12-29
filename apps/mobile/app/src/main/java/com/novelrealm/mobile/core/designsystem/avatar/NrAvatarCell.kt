package com.novelrealm.mobile.core.designsystem.avatar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

private val ACTION_WIDTH = 78.dp

@Composable
internal fun NrAvatarCell(label: String, modifier: Modifier = Modifier, mark: NrAvatarMark = NrAvatarMark.Action,
    avatar: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val action = mark == NrAvatarMark.Action
    val gap = if (action) NrSocialGeometry.lineGap else NrSpace.xs
    val cell = if (action) modifier.width(ACTION_WIDTH * LocalDensity.current.fontScale.coerceAtLeast(1f))
        else modifier.padding(vertical = NrSpace.xs)

    Column(cell, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(gap)) {
        Box(Modifier.clearAndSetSemantics {}) {
            avatar()

            markIcon(mark)?.let { (icon, tint) ->
                NrIcon(NrIconSpec(icon, size = NrSize.iconInline), Modifier.align(Alignment.BottomEnd)
                    .background(colors.surfaceContainerHigh, NrShape.circle), tint = tint)
            }
        }

        NrText(NrTextRole.Meta, label, options = NrTextOptions(
            color = if (mark == NrAvatarMark.Failed) colors.error else colors.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center))
    }
}

@Composable
@ReadOnlyComposable
private fun markIcon(mark: NrAvatarMark): Pair<ImageVector, Color>? {
    val colors = MaterialTheme.colorScheme

    return when (mark) {
        NrAvatarMark.Action, NrAvatarMark.None -> null
        NrAvatarMark.Picked -> Icons.Filled.CheckCircle to colors.primary
        NrAvatarMark.Sent -> Icons.Filled.CheckCircle to colors.onSurfaceVariant
        NrAvatarMark.Waiting -> Icons.Filled.Schedule to colors.onSurfaceVariant
        NrAvatarMark.Failed -> Icons.Filled.Error to colors.error
    }
}
