package com.novelrealm.mobile.feature.forge.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.core.designsystem.editor.NrEditorGeometry
import com.novelrealm.mobile.feature.forge.editor.ForgeAction
import com.novelrealm.mobile.feature.forge.editor.ForgeUiState
import com.novelrealm.mobile.feature.forge.tab.FormatTab
import com.novelrealm.mobile.feature.forge.tab.GroundTab
import com.novelrealm.mobile.feature.forge.tab.SignatureTab
import com.novelrealm.mobile.feature.forge.tab.StyleTab
import com.novelrealm.mobile.feature.forge.tab.TextTab
import com.novelrealm.mobile.feature.forge.view.ForgeTab

/** The open tool, or the free choice of a colour in its place. It scrolls where the letters are too large for it. */
@Composable
internal fun ForgePanel(state: ForgeUiState, onAction: (ForgeAction) -> Unit, modifier: Modifier = Modifier) {
    val picker = state.view.picker

    if (picker != null) return TintPicker(picker, state, onAction, modifier.verticalScroll(rememberScrollState()))

    key(state.view.tab) {
        Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
            Arrangement.spacedBy(NrEditorGeometry.rowGap)) {
            when (state.view.tab) {
                ForgeTab.STYLE -> StyleTab(state, onAction)
                ForgeTab.GROUND -> GroundTab(state, onAction)
                ForgeTab.TEXT -> TextTab(state, onAction)
                ForgeTab.SIGNATURE -> SignatureTab(state, onAction)
                ForgeTab.FORMAT -> FormatTab(state, onAction)
            }
        }
    }
}
