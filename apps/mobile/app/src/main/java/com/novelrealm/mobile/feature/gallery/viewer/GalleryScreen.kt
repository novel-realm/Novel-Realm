package com.novelrealm.mobile.feature.gallery.viewer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDarkRoom
import com.novelrealm.mobile.core.designsystem.surface.NrHiddenBars
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.sendto.ShareEffect
import com.novelrealm.mobile.core.ui.viewer.arrival
import com.novelrealm.mobile.core.ui.viewer.rememberDismiss
import com.novelrealm.mobile.core.ui.viewer.rememberDownload
import com.novelrealm.mobile.feature.gallery.chrome.GalleryActions
import com.novelrealm.mobile.feature.gallery.chrome.GalleryTopBar
import com.novelrealm.mobile.feature.gallery.page.GalleryPage
import com.novelrealm.mobile.feature.gallery.page.PageEvents

/**
 * The images of a post full screen, one at a time, on black. A swipe sideways goes to the next one or back, a swipe
 * down or Back closes, a tap hides the chrome or shows it again, a double tap or a pinch zooms.
 */
@Composable
internal fun GalleryScreen(navigation: GalleryNavigation, modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptics = rememberNrHaptics()
    val events = GalleryEvents(navigation, viewModel::onAction,
        rememberDownload({ CardMediaRepository.filename(null) }) { viewModel.onAction(GalleryAction.Save(it)) })

    ShareEffect(state.send) { viewModel.onAction(GalleryAction.Consumed) }
    SideEffect(state.notice) { if (state.notice != null) haptics.reject() }

    GalleryContent(state, events, modifier)
}

internal class GalleryEvents(val navigation: GalleryNavigation, val onAction: (GalleryAction) -> Unit,
    val save: () -> Unit)

/** The viewer as its state draws it: the images in a pager, the chrome over them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GalleryContent(state: GalleryUiState, events: GalleryEvents, modifier: Modifier = Modifier) {
    val motion = materialAppearance().motion
    val pager = rememberPagerState(state.index) { state.items.size }
    var chrome by rememberSaveable { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    val chromeShown = chrome && !zoomed
    val shown = animateFloatAsState(if (chromeShown) 1f else 0f, motion.effect(), label = "chrome")
    val opacity = { shown.value }
    val drop = rememberDismiss(!zoomed, motion) { events.navigation.onBack() }
    val show by rememberUpdatedState(events.onAction)

    SideEffect(pager.currentPage) { show(GalleryAction.Show(pager.currentPage)) }

    val hidden = if (chromeShown) NrHiddenBars.NONE else NrHiddenBars.STATUS

    NrDarkRoom(modifier, hidden, NrPigment.black) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)) {
                GalleryBar(NrSize.row, opacity) { GalleryTopBar(state, events.navigation.onBack) }

                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().then(drop.modifier).arrival(motion),
                    beyondViewportPageCount = 1, userScrollEnabled = !zoomed) { page ->
                    GalleryPage(state, page, PageEvents({ chrome = !chrome }) { zoomed = it },
                        Modifier.padding(PaddingValues(horizontal = NrSpace.lg, vertical = NrSpace.md)))
                }

                GalleryBar(NrSize.bar, opacity) { GalleryActions(state, events) }
            }

            val notice = state.notice?.let { NrNotice("${it.name}-${state.notices}", it.failure) }

            NrSnackbarHost(NrNoticeQueue(listOfNotNull(notice)) { _, _ -> events.onAction(GalleryAction.Consumed) },
                Modifier.align(Alignment.BottomCenter).padding(bottom = NrSize.bar)
                    .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility))
        }
    }
}

@Composable
private fun GalleryBar(height: Dp, shown: () -> Float, content: @Composable () -> Unit) {
    val visible by remember(shown) { derivedStateOf { shown() > 0f } }

    Box(Modifier.fillMaxWidth().height(height).graphicsLayer { alpha = shown() }) {
        if (visible) content()
    }
}
