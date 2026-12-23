package com.novelrealm.mobile.feature.messages.entry

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost

/** The session of the activity, which the screens of the messages share. */
@Composable
internal fun messageSession(): MessageSessionViewModel {
    val activity = LocalActivity.current

    return if (activity is ComponentActivity) viewModel(activity, factory = MessageSessionViewModel.Factory)
    else viewModel(factory = MessageSessionViewModel.Factory)
}

/**
 * The messages while the member is signed in, whatever screen they are on: the root draws its snackbar over every
 * one, so that a conversation removed says so, with « Annuler », where the member comes back to. [modifier] places it.
 */
@Composable
internal fun MessageSessionScreen(modifier: Modifier = Modifier,
    viewModel: MessageSessionViewModel = messageSession()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val online = networkAvailable()

    LifecycleStartEffect(viewModel, online) {
        if (online) viewModel.onAction(MessageSessionAction.Online)
        onStopOrDispose {}
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(MessageSessionAction.Start)
        onPauseOrDispose { viewModel.onAction(MessageSessionAction.Stop) }
    }

    NrSnackbarHost(NrNoticeQueue(state.notices) { id, result ->
        viewModel.onAction(MessageSessionAction.Resolve(id, result))
    }, modifier)
}
