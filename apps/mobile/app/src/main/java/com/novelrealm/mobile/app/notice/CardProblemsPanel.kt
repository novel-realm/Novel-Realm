package com.novelrealm.mobile.app.notice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost

@Composable
internal fun CardProblemsPanel(modifier: Modifier = Modifier,
    viewModel: CardProblemsViewModel = viewModel(factory = CardProblemsViewModel.Factory)) {
    val problem by viewModel.uiState.collectAsStateWithLifecycle()

    NrSnackbarHost(NrNoticeQueue(listOfNotNull(problem)) { id, _ ->
        viewModel.onAction(CardProblemsAction.Dismiss(id))
    }, modifier)
}
