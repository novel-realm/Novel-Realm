package com.novelrealm.mobile.core.designsystem.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/** The selected palette keeps a ring around its colour or picture. */
@Composable
fun NrSwatch(spec: NrSwatchSpec, onClick: () -> Unit, modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit) {
    val colors = materialAppearance().colors
    val ring = if (spec.selected) colors.ink else Color.Transparent

    Box(modifier.size(NrSize.touch).clip(NrShape.circle)
        .selectable(spec.selected, enabled = spec.enabled, role = Role.RadioButton, onClick = onClick)
        .semantics { contentDescription = spec.description }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(NrSize.touch).border(NrLayout.focusStroke, ring, NrShape.circle)
            .padding(NrSpace.xs).clip(NrShape.circle).background(spec.palette),
            contentAlignment = Alignment.Center, content = content)
    }
}

data class NrSwatchSpec(val description: String, val selected: Boolean, val palette: Brush, val enabled: Boolean)
