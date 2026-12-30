package com.novelrealm.mobile.feature.forge.over

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.styles.SavedStyle
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusCard
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusCardSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.tile.NrTileSize
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.StyleCommand
import com.novelrealm.mobile.feature.forge.tile.ForgeStyle
import com.novelrealm.mobile.feature.forge.tile.StyleDesk
import com.novelrealm.mobile.feature.forge.tile.StylePicture
import com.novelrealm.mobile.feature.forge.tile.worn
import com.novelrealm.mobile.feature.forge.view.ForgeLayer

/** What a member does with one of their own styles; null once the menu is closed, which it stays a moment to leave. */
@Composable
internal fun StyleMenu(style: SavedStyle?, desk: StyleDesk, onDismiss: () -> Unit) {
    val last = remember { mutableStateOf(style) }
    val shown = style ?: last.value

    SideEffect(style) { if (style != null) last.value = style }

    NrFocusCard(NrFocusCardSpec(style != null, shown?.name.orEmpty(), shown?.let { actions(it, desk) }.orEmpty()),
        onDismiss) {
        val preview = NrTileSize.styleInMenu

        shown?.let { Box(Modifier.size(preview)) { StylePicture(ForgeStyle.of(it), preview, desk.state) } }
    }
}

@Composable
private fun actions(style: SavedStyle, desk: StyleDesk): List<NrMenuItemSpec> {
    val run = { command: StyleCommand -> desk.onAction(ForgeAction.Style(command)) }
    val first = if (style.first) R.string.forge_style_first_off_label else R.string.forge_style_first_on_label

    return listOf(
        NrMenuItemSpec(stringResource(R.string.forge_style_rename_label), { desk.show(ForgeLayer.Rename(style.id)) },
            Icons.Outlined.Edit),
        NrMenuItemSpec(stringResource(first), { run(StyleCommand.First(style)) }, Icons.Filled.Star),
        NrMenuItemSpec(stringResource(R.string.forge_style_send_label), {
            desk.onAction(ForgeStyle.of(style).worn)
            desk.onAction(ForgeAction.Share)
        }, Icons.AutoMirrored.Outlined.Send),
        NrMenuItemSpec(stringResource(R.string.common_delete), { run(StyleCommand.Delete(style)) },
            Icons.Outlined.Delete, destructive = true),
    )
}
