package com.novelrealm.mobile.core.designsystem.chip

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

/** A row of independent chips, each one tap to switch, the switched ones filled. */
@Composable
fun NrTogglePills(pills: List<NrTogglePill>, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(NrSpace.sm, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        pills.forEachIndexed { index, pill ->
            NrFilterChip(pill, { onToggle(index) })
        }
    }
}

/** Mihon's filter chip: the corners, the height and the colours are Material's own, which the theme gives. */
@Composable
fun NrFilterChip(pill: NrTogglePill, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null) {
    FilterChip(pill.on, onClick, { Text(pill.label) }, modifier,
        leadingIcon = icon?.let { { NrIcon(NrIconSpec(it, size = FilterChipDefaults.IconSize)) } })
}

/** A chip that adds something or leaves it out. */
data class NrTogglePill(val label: String, val on: Boolean)
