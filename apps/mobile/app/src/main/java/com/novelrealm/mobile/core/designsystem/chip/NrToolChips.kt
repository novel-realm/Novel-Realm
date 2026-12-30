package com.novelrealm.mobile.core.designsystem.chip

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.gesture.compactTouchTarget
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

internal val ToolInset = NrSpace.lg

/** The pages of an editor's panel, one chip each, in a row that scrolls to the open one. */
@Composable
fun <T> NrToolChips(group: NrChoiceGroup<T>, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    ToolRow(modifier.selectableGroup()) {
        group.options.forEach { option ->
            FilterPill(option, option.id == group.selected, NrPillLook(follow = true, tool = true)) {
                onSelect(option.id)
            }
        }
    }
}

/** What an editor adds or leaves out, one chip each; those that are on wear a check. */
@Composable
fun NrToolToggles(pills: List<NrTogglePill>, onToggle: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberNrHaptics()

    ToolRow(modifier) {
        pills.forEachIndexed { index, pill ->
            TogglePill(pill, {
                haptics.tick()
                onToggle(index)
            }, NrPillLook(tool = true, icon = Icons.Filled.Check.takeIf { pill.on }))
        }
    }
}

@Composable
private fun ToolRow(modifier: Modifier = Modifier, chips: @Composable () -> Unit) {
    val row = if (LocalDensity.current.fontScale > 1f) modifier else modifier.compactTouchTarget(NrSize.iconState)

    Row(row.fillMaxWidth().horizontalScroll(rememberScrollState())
        .padding(horizontal = ToolInset), Arrangement.spacedBy(NrSpace.sm), Alignment.CenterVertically) { chips() }
}
