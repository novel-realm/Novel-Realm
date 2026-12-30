package com.novelrealm.mobile.feature.forge.editor

import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.surface.NrDarkRoom
import com.novelrealm.mobile.core.designsystem.surface.NrHiddenBars
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.feature.forge.frame.ForgeLayout
import com.novelrealm.mobile.feature.forge.frame.rememberOpening
import com.novelrealm.mobile.feature.forge.over.ForgeLayers

/** La Forge: a card and its tools, always in the dark. */
@Composable
internal fun ForgeScreen(navigation: ForgeNavigation, modifier: Modifier = Modifier,
    viewModel: ForgeViewModel = viewModel(factory = ForgeViewModel.Factory)) {
    val live = viewModel.uiState.collectAsStateWithLifecycle()
    val controls = remember(viewModel) { viewModel.uiState.controls() }
    val tools by controls.collectAsStateWithLifecycle<ForgeUiState?>(initialValue = null)
    val state = tools ?: live.value
    val onAction = viewModel::onAction
    val opening = rememberOpening(navigation.grows)
    val close = { onAction(ForgeAction.Close) }
    val back = { state.view.back()?.let { onAction(ForgeAction.Show(it)) } ?: close() }

    Upright()
    ForgeExits(state, navigation, onAction)
    BackHandler(onBack = back)

    NrDarkRoom(modifier.fillMaxSize().onKeyEvent { event ->
        val escape = event.key == Key.Escape

        if (escape && event.type == KeyEventType.KeyUp) back()

        escape
    }, if (state.view.alone) NrHiddenBars.STATUS else NrHiddenBars.NONE, NrPigment.transparent) {
        ForgeLayout(state.copy(live = { live.value }), onAction, close, opening)

        ForgeLayers(state, onAction)
    }
}

/** Keeps the work when the screen is left, and leaves when the ViewModel says so. */
@Composable
private fun ForgeExits(state: ForgeUiState, navigation: ForgeNavigation, onAction: (ForgeAction) -> Unit) {
    val send by rememberUpdatedState(onAction)

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { send(ForgeAction.Pause) }

    MoveWhenResumed(state.exit != null) {
        val shared = state.exit?.shared
        onAction(ForgeAction.Left)

        if (shared == null) navigation.onBack() else navigation.onShare(shared)
    }
}

/** A card is taller than wide: the phone stays upright while it is being made. */
@Composable
private fun Upright() {
    val activity = LocalActivity.current

    DisposableEffect(activity) {
        val before = activity?.requestedOrientation
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        onDispose {
            if (before != null && !activity.isChangingConfigurations) activity.requestedOrientation = before
        }
    }
}
