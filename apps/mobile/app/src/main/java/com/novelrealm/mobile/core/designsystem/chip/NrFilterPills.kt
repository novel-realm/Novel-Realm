package com.novelrealm.mobile.core.designsystem.chip

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.reveal.revealedWhen
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

/**
 * A filter at the head of a list: one of Mihon's filter chips per choice, the chosen one filled. A choice's
 * [NrChoice.count] rides at its end in a small accent pill. It leaves the tabs above it the only tabs. In a row that
 * scrolls, [followSelection] brings the chosen chip into view each time the choice changes, as when a pager the chips
 * stand for moves under a swipe.
 */
@Composable
fun <T> NrFilterPills(group: NrChoiceGroup<T>, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
    followSelection: Boolean = false) {
    if (group.options.isEmpty()) return

    Row(modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(NrSpace.sm),
        verticalAlignment = Alignment.CenterVertically) {
        group.options.forEach { option ->
            FilterPill(option, option.id == group.selected, NrPillLook(followSelection)) { onSelect(option.id) }
        }
    }
}

@Composable
internal fun <T> FilterPill(choice: NrChoice<T>, selected: Boolean, look: NrPillLook, onSelect: () -> Unit) {
    val haptics = rememberNrHaptics()
    val count = choice.count?.takeIf { it > 0 }
    val inset = if (look.tool) ToolInset else NrSpace.none
    val spoken = count?.let { "${choice.label}, $it" } ?: choice.label

    FilterChip(selected, onClick = {
        if (!selected) {
            haptics.tick()
            onSelect()
        }
    }, label = { Text(choice.label, maxLines = 1) },
        modifier = Modifier.revealedWhen(look.follow && selected, inset).semantics {
            role = Role.RadioButton
            contentDescription = spoken
        },
        enabled = choice.enabled, trailingIcon = count?.let { { CountPill(it) } },
        border = look.border(selected, choice.enabled), contentPadding = look.padding())
}

/** The count of a chip, in the accent. */
@Composable
private fun CountPill(count: Long) {
    val colors = MaterialTheme.colorScheme

    Box(Modifier.sizeIn(minWidth = NrSize.iconInline, minHeight = NrSize.iconInline).clip(NrShape.pill)
        .background(colors.primary).padding(horizontal = NrSpace.xs),
        contentAlignment = Alignment.Center) {
        Text(count.toString(), style = MaterialTheme.typography.labelMedium, color = colors.onPrimary,
            fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
