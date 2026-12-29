package com.novelrealm.mobile.feature.socialfeed.likes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.rememberViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.feature.socialfeed.chrome.FeedRefreshEffect

/** The ViewModel lives as long as the sheet, so that each opening asks the server again. */
@Composable
internal fun LikesPanel(heart: PressedHeart, onOpenMember: (Long) -> Unit, exit: NrSheetExit,
    viewModel: LikesViewModel = viewModel(viewModelStoreOwner = rememberViewModelStoreOwner(),
        factory = LikesViewModel.factory(heart))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val close by rememberUpdatedState(exit.close)
    val openMember: (Long) -> Unit = { id ->
        exit.close()
        onOpenMember(id)
    }

    FeedRefreshEffect { viewModel.onAction(LikesAction.Poll) }

    SideEffect(state.gone) { if (state.gone) close() }

    LikesSheet(state, LikesSheetActions(openMember, exit, viewModel::onAction))
}
