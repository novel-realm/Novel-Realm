package com.novelrealm.mobile.core.designsystem.chart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole

/** One figure of a dashboard: the number large, its label small under it. */
@Composable
fun NrStatFigure(stat: NrStat, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}.padding(vertical = NrSpace.sm),
        verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        val style = MaterialTheme.typography.headlineMedium
        val height = with(LocalDensity.current) { style.lineHeight.toDp() }

        Row(Modifier.height(height), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
            stat.icon?.let { Icon(it, null, Modifier.size(NrSize.iconAction), tint = stat.tint) }

            Text(stat.value, style = style.copy(lineHeight = TextUnit.Unspecified), maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 1.sp, maxFontSize = style.fontSize))
        }

        NrText(NrTextRole.Meta, stat.label)
    }
}

/** A figure and what it counts, such as "128" over "Chapitres lus"; [icon] stands before the figure, in [tint]. */
data class NrStat(val value: String, val label: String, val icon: ImageVector? = null,
    val tint: Color = Color.Unspecified)
