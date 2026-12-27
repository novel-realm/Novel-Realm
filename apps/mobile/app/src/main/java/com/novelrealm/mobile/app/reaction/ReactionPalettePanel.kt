package com.novelrealm.mobile.app.reaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPaletteEvents

/** One search per navigation entry, shared by the pickers and quick bars on that screen. */
@Composable
internal fun ReactionPalettePanel(
    viewModel: ReactionPaletteViewModel = viewModel(factory = ReactionPaletteViewModel.Factory),
    content: @Composable (ReactionPalette) -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val events = remember(viewModel) {
        ReactionPaletteEvents(
            onUse = { viewModel.onAction(ReactionPaletteAction.Use(it)) },
            onTone = { base, variant -> viewModel.onAction(ReactionPaletteAction.ChooseTone(base, variant)) },
            onSearch = { viewModel.onAction(ReactionPaletteAction.Search(it)) },
        )
    }

    val locale = LocalConfiguration.current.locales[0]
    val palette = remember(uiState, events, locale) { uiState.toPalette(events, locale) }

    content(palette)
}
