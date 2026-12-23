package com.novelrealm.mobile.feature.socialfeed.hidden

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost

/** The snackbar of a post hidden from its page, over the screen the member comes back to. [modifier] places it. */
@Composable
internal fun HiddenPostsScreen(modifier: Modifier = Modifier,
    viewModel: HiddenPostsViewModel = viewModel(factory = HiddenPostsViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    NrSnackbarHost(NrNoticeQueue(state.notices) { id, result ->
        viewModel.onAction(HiddenPostsAction.NoticeEnded(id, result))
    }, modifier)
}
