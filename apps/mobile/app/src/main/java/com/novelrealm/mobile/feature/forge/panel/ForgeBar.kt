package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHistory
import com.novelrealm.mobile.core.designsystem.toolpanel.NrHistoryPair
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeTask
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState

@Composable
internal fun ForgeBar(state: ForgeUiState, onAction: (ForgeAction) -> Unit, onClose: () -> Unit,
    modifier: Modifier = Modifier) {
    val word = if (state.fresh || state.work == null) R.string.common_save else R.string.forge_saved_label
    val save = NrPillSpec(stringResource(word), NrPillStyle.Accent, state.task == ForgeTask.SAVE,
        size = NrPillSize.Bar, enabled = state.fresh)
    val history = NrHistory(state.work?.canUndo == true, state.work?.canRedo == true)

    CentredBar(modifier) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close), onClose)
        NrPillButton(save, { onAction(ForgeAction.Save) })
        NrHistoryPair(history, { onAction(ForgeAction.Undo) }, { onAction(ForgeAction.Redo) })
    }
}

/** The start, the end, then what stands in the middle of the whole bar as long as the end leaves it the room. */
@Composable
private fun CentredBar(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier.fillMaxWidth()) { measurables, constraints ->
        val parts = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
        val (start, end) = parts
        val height = maxOf(constraints.minHeight, parts.maxOf { it.height })

        // Allow for the 48 dp touch targets around the smaller history discs before spending room on margins.
        val free = constraints.maxWidth - parts.sumOf { it.width } - NrSpace.sm.roundToPx()
        val edge = free.coerceAtLeast(0) / 2
        val inset = minOf(edge, NrSpace.xs.roundToPx())
        val from = constraints.maxWidth - minOf(edge, NrSpace.md.roundToPx()) - end.width

        layout(constraints.maxWidth, height) {
            start.placeRelative(inset, (height - start.height) / 2)
            end.placeRelative(from, (height - end.height) / 2)
            parts.drop(2).forEach { middle ->
                val centred = (constraints.maxWidth - middle.width) / 2
                val preferred = minOf(centred, from - NrSpace.sm.roundToPx() - middle.width)
                val clear = inset + start.width + NrSpace.xs.roundToPx()

                middle.placeRelative(maxOf(clear, preferred), (height - middle.height) / 2)
            }
        }
    }
}
