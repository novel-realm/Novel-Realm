package com.novelrealm.mobile.core.designsystem.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrProgress
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.materialColors

private val CIRCLE = NrSize.touch - NrSpace.sm

/** A destination of a share row: a circle with its icon over a short label, the whole of it one target. */
@Composable
fun NrDestination(spec: NrDestinationSpec, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = materialColors()

    Column(modifier.widthIn(min = NrSize.touch).clip(NrShape.small)
        .clickable(!spec.busy, role = Role.Button, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        Box(Modifier.size(CIRCLE).clip(NrShape.circle).background(colors.surfaceRaised),
            contentAlignment = Alignment.Center) {
            if (spec.busy) NrProgress(Modifier.size(NrSize.iconInline), decorative = true)
            else NrIcon(NrIconSpec(spec.icon), tint = colors.ink)
        }

        NrText(NrTextRole.Meta, spec.label)
    }
}

data class NrDestinationSpec(val label: String, val icon: ImageVector, val busy: Boolean = false)
