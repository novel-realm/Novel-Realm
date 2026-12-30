package com.novelrealm.mobile.core.designsystem.toolpanel

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.color.raisedColor
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace

private val DISC = 40.dp
private val GLYPH = 22.dp
private const val IDLE_ALPHA = 0.32f

/** Whether there is a step to take back, and one to put back. */
@Immutable
data class NrHistory(val canUndo: Boolean, val canRedo: Boolean) {
    val empty: Boolean get() = !canUndo && !canRedo
}

/** Undo and redo as two round buttons, the one with nothing to do faint; nothing at all before the first change. */
@Composable
fun NrHistoryPair(history: NrHistory, onUndo: () -> Unit, onRedo: () -> Unit, modifier: Modifier = Modifier) {
    if (history.empty) return

    Row(modifier, Arrangement.spacedBy(NrSpace.sm)) {
        HistoryButton(NrIconSpec(NrGlyphs.Undo, stringResource(R.string.common_undo), GLYPH), history.canUndo, onUndo)
        HistoryButton(NrIconSpec(NrGlyphs.Redo, stringResource(R.string.common_redo), GLYPH),
            history.canRedo, onRedo)
    }
}

@Composable
private fun HistoryButton(icon: NrIconSpec, ready: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(DISC).alpha(if (ready) 1f else IDLE_ALPHA).clip(NrShape.circle).background(raisedColor())
        .clickable(ready, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = icon.description.orEmpty() }, Alignment.Center) {
        NrIcon(icon.copy(description = null))
    }
}
