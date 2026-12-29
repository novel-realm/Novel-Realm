package com.novelrealm.mobile.feature.quote.gallery.viewer

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.runtime.NonRestartableComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.designsystem.color.NrPigment
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDarkSystemBars
import com.novelrealm.mobile.core.designsystem.surface.NrHiddenBars
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceTint
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.feature.quote.ambient.ForgeAmbient
import com.novelrealm.mobile.feature.quote.gallery.chrome.GalleryActions
import com.novelrealm.mobile.feature.quote.gallery.chrome.GalleryEffects
import com.novelrealm.mobile.feature.quote.gallery.chrome.GalleryTopBar
import com.novelrealm.mobile.feature.quote.gallery.chrome.rememberGallerySave
import com.novelrealm.mobile.feature.quote.gallery.page.GalleryPage
import com.novelrealm.mobile.feature.quote.gallery.page.PageEvents
import com.novelrealm.mobile.feature.quote.gallery.page.arrival
import com.novelrealm.mobile.feature.quote.gallery.page.rememberDismiss

/**
 * Cards and images full screen, one at a time, on a dark room: a card on the tint of its print, an image on black. A
 * swipe sideways goes to the next item or back, a swipe down or Back closes, a tap hides the chrome or shows it again,
 * a double tap or a pinch zooms. Everyone shares and downloads, reaches the novel, and the author changes their card.
 */
@Composable
internal fun GalleryScreen(navigation: GalleryNavigation, modifier: Modifier = Modifier,
    viewModel: GalleryViewModel = viewModel(factory = GalleryViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val latest = rememberUpdatedState(state)
    val save = rememberGallerySave(state, viewModel::onAction)
    val onAction: (GalleryAction) -> Unit = { action ->
        val item = latest.value.current
        val command = (action as? GalleryAction.Run)?.command

        if (action is GalleryAction.Show) navigation.onPage(action.index)

        when {
            action == GalleryAction.Close -> navigation.onBack()
            command == GalleryCommand.SAVE -> save()
            command == GalleryCommand.NOVEL -> item?.novel()?.let(navigation.onOpenNovel)
            command == GalleryCommand.EDIT -> (item as? GalleryItem.Card)?.let { navigation.onEdit(it.source()) }
            command == GalleryCommand.SEND -> (item as? GalleryItem.Card)?.source()?.messageShare()
                ?.let(navigation.onSendTo)
            command == GalleryCommand.POST -> (item as? GalleryItem.Card)?.postId?.let(navigation.onOpenPost)
            else -> viewModel.onAction(action)
        }
    }

    GalleryEffects(state, viewModel::onAction)
    NovelRealmTheme(materialAppearance().inTheDark()) {
        NrSurface(NrSurfaceSpec(shape = NrShape.none, tint = NrSurfaceTint(NrPigment.black, colors.ink)),
            modifier) { GalleryContent(state, onAction) }
    }
}

/** The viewer as its state draws it: the room, the items in a pager, the chrome over them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GalleryContent(state: GalleryUiState, onAction: (GalleryAction) -> Unit, modifier: Modifier = Modifier) {
    val motion = materialAppearance().motion
    val pager = rememberPagerState(state.index) { state.items.size }
    var chrome by rememberSaveable { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    val chromeShown = chrome && !zoomed
    val shown = animateFloatAsState(if (chromeShown) 1f else 0f, motion.effect(), label = "chrome")
    val visible by remember { derivedStateOf { shown.value > 0f } }
    val drop = rememberDismiss(!zoomed, motion) { onAction(GalleryAction.Close) }
    var width by remember { mutableIntStateOf(0) }

    PrintRequests(pager.currentPage, width, onAction)
    GalleryBars(chromeShown)

    Box(modifier.fillMaxSize()) {
        GalleryRoom(state, pager.currentPage, Modifier.fillMaxSize().graphicsLayer { alpha = 1f - drop.progress() })
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBarsIgnoringVisibility)
            .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility)) {
            Box(Modifier.fillMaxWidth().height(NrSize.row).graphicsLayer { alpha = shown.value }) {
                if (visible) GalleryTopBar(state, onAction)
            }

            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().onSizeChanged { width = it.width }
                .then(drop.modifier).arrival(motion), beyondViewportPageCount = 1,
                userScrollEnabled = !zoomed) { page ->
                GalleryPage(state, page, PageEvents({ chrome = !chrome }) { zoomed = it },
                    Modifier.padding(PaddingValues(horizontal = NrSpace.lg, vertical = NrSpace.md)))
            }

            Box(Modifier.fillMaxWidth().height(NrSize.bar).graphicsLayer { alpha = shown.value }) {
                if (visible) GalleryActions(state, onAction)
            }
        }

        val notice = state.notice?.let { NrNotice("${it.name}-${state.notices}", it.message) }

        NrSnackbarHost(NrNoticeQueue(listOfNotNull(notice)) { _, _ -> onAction(GalleryAction.Consumed) },
            Modifier.align(Alignment.BottomCenter).padding(bottom = NrSize.bar)
                .windowInsetsPadding(WindowInsets.navigationBarsIgnoringVisibility))
    }
}

/** The status bar follows the chrome: hidden with it, a swipe from the edge shows it a moment. */
@Composable
@NonRestartableComposable
private fun GalleryBars(chromeShown: Boolean) =
    NrDarkSystemBars(if (chromeShown) NrHiddenBars.NONE else NrHiddenBars.STATUS)

/** Once the pager has a [width], the prints of the viewer: all of them at each width, and the [page] shown. */
@Composable
private fun PrintRequests(page: Int, width: Int, onAction: (GalleryAction) -> Unit) {
    val act by rememberUpdatedState(onAction)

    SideEffect(width) { if (width > 0) act(GalleryAction.Refresh(width)) }
    SideEffect(page, width) { if (width > 0) act(GalleryAction.Show(page, width)) }
}

/** A card on the tint of its print, an image on black, the one fading into the other as a swipe changes kind. */
@Composable
private fun GalleryRoom(state: GalleryUiState, page: Int, modifier: Modifier = Modifier) {
    val appearance = materialAppearance()
    val card = state.items.getOrNull(page) is GalleryItem.Card

    Crossfade(card, modifier, appearance.motion.effect(), label = "room") { tinted ->
        if (tinted) ForgeAmbient(state.prints[page], appearance, dim = false, Modifier.fillMaxSize())
        else Box(Modifier.fillMaxSize().background(NrPigment.black))
    }
}
