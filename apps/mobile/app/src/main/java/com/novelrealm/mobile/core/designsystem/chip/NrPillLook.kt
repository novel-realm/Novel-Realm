package com.novelrealm.mobile.core.designsystem.chip

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

/**
 * How a chip stands in its row: whether the row [follow]s the choice, its leading [icon], and whether it is a [tool]
 * of an editor, with closer sides and a stronger line than Mihon's.
 */
@Immutable
internal data class NrPillLook(val follow: Boolean = false, val tool: Boolean = false, val icon: ImageVector? = null) {
    @Composable
    fun border(selected: Boolean, enabled: Boolean = true): BorderStroke = if (tool) {
        FilterChipDefaults.filterChipBorder(enabled, selected, borderColor = MaterialTheme.colorScheme.outline)
    } else {
        FilterChipDefaults.filterChipBorder(enabled, selected)
    }

    /** A tool keeps twelve points on each side, of which Material adds half around a label and none before an icon. */
    fun padding(): PaddingValues {
        if (!tool) return FilterChipDefaults.ContentPadding

        val beside = NrSpace.md / 2

        return PaddingValues(start = if (icon == null) beside else NrSpace.md, end = beside)
    }
}
