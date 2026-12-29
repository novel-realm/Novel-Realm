package com.novelrealm.mobile.feature.reader.quote.creation

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState
import com.novelrealm.mobile.feature.reader.quote.selection.rememberQuoteSelectionState

@Composable
internal fun NrAppearance.QuotePanel(
    chapter: QuoteChapter,
    viewModel: ChapterQuoteViewModel = viewModel(
        factory = ChapterQuoteViewModel.factory(chapter.id),
    ),
    online: Boolean = networkAvailable(),
    content: @Composable (QuoteSelectionState) -> Unit,
) {
    val selection = rememberQuoteSelectionState(chapter.blocks, viewModel.uiState, viewModel::onAction)
    val activity = LocalActivity.current

    LaunchedEffect(viewModel, chapter.blocks, online) { viewModel.followQuotes() }

    DisposableEffect(viewModel, activity) {
        onDispose { if (activity?.isChangingConfigurations != true) viewModel.onAction(ChapterQuoteAction.Leave) }
    }

    QuoteMotionEffect(selection, motion)
    content(selection)
}
