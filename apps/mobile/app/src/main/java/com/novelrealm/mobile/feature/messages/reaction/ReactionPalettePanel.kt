package com.novelrealm.mobile.feature.messages.reaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPalette
import com.novelrealm.mobile.core.ui.emoji.palette.ReactionPaletteEvents

/** Gives its [content] the reader's emoji palette, for the quick bar and the picker of a conversation. */
@Composable
internal fun ReactionPalettePanel(
    viewModel: ReactionPaletteViewModel = viewModel(key = PALETTE_KEY, factory = ReactionPaletteViewModel.Factory),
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

// Its own key: under one ViewModelStoreOwner, the palette of the other feature is another class.
private const val PALETTE_KEY = "message-reaction-palette"
