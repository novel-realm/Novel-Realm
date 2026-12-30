package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.editor.NrToolDock
import com.novelrealm.mobile.core.designsystem.editor.NrToolItem
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.view.ForgeTab
import com.novelrealm.mobile.feature.forge.view.ForgeView

/** The five tools of La Forge. */
@Composable
internal fun ForgeDock(view: ForgeView, onAction: (ForgeAction) -> Unit, modifier: Modifier = Modifier) {
    val tools = ForgeTab.entries.map { it.item() }

    NrToolDock(tools, view.tab.ordinal, { onAction(ForgeAction.Show(view.opened(ForgeTab.entries[it]))) },
        modifier.padding(horizontal = NrSpace.xs))
}

@Composable
private fun ForgeTab.item(): NrToolItem = when (this) {
    ForgeTab.STYLE -> NrToolItem(stringResource(R.string.forge_tab_style_label), NrGlyphs.QuoteCard)
    ForgeTab.GROUND -> NrToolItem(stringResource(R.string.forge_tab_ground_label), Icons.Outlined.Image)
    ForgeTab.TEXT -> NrToolItem(stringResource(R.string.forge_tab_text_label), Icons.Outlined.TextFields)
    ForgeTab.SIGNATURE -> NrToolItem(stringResource(R.string.forge_tab_signature_label), Icons.Outlined.Badge)
    ForgeTab.FORMAT -> NrToolItem(stringResource(R.string.forge_tab_format_label), Icons.Outlined.AspectRatio)
}
