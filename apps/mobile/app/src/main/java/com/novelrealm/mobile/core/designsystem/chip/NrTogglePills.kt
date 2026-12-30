package com.novelrealm.mobile.core.designsystem.chip

import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec

/** Mihon's filter chip: the corners, the height and the colours are Material's own, which the theme gives. */
@Composable
fun NrFilterChip(pill: NrTogglePill, onClick: () -> Unit, modifier: Modifier = Modifier,
    icon: ImageVector? = null) = TogglePill(pill, onClick, NrPillLook(icon = icon), modifier)

@Composable
internal fun TogglePill(pill: NrTogglePill, onClick: () -> Unit, look: NrPillLook, modifier: Modifier = Modifier) {
    FilterChip(pill.on, onClick, { Text(pill.label) }, modifier,
        leadingIcon = look.icon?.let { { NrIcon(NrIconSpec(it, size = FilterChipDefaults.IconSize)) } },
        border = look.border(pill.on), contentPadding = look.padding())
}

/** A chip that adds something or leaves it out. */
data class NrTogglePill(val label: String, val on: Boolean)
