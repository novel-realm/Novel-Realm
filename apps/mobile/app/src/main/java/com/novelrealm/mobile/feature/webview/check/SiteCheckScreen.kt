package com.novelrealm.mobile.feature.webview.check

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.sheet.DialogSystemBars
import com.novelrealm.mobile.core.designsystem.theme.materialDark
import com.novelrealm.mobile.feature.webview.page.WebPage
import com.novelrealm.mobile.feature.webview.page.WebPageEvents
import com.novelrealm.mobile.feature.webview.page.WebPageState
import com.novelrealm.mobile.feature.webview.page.WebViewUiState
import com.novelrealm.mobile.feature.webview.page.rememberWebPageState
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/** As LNReader, which looks at the page of a check once a second: one may give way to the site without a new load. */
private val LOOK_EVERY = 1.seconds

/**
 * The check a site asks for, over the screen whose request met it: its page, for the member to pass it there. It
 * closes by itself once they did; the cross and the back gesture leave it, and that request then fails.
 */
@Composable
internal fun SiteCheckScreen(modifier: Modifier = Modifier,
    viewModel: SiteCheckViewModel = viewModel(factory = SiteCheckViewModel.Factory)) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = uiState.page ?: return
    val leave = { viewModel.onAction(SiteCheckAction.Leave) }

    Dialog(leave, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DialogSystemBars(materialDark(), navigationColor = null)
        key(state.url) { CheckPage(state, viewModel::onAction, modifier) }
    }
}

@Composable
private fun CheckPage(state: WebViewUiState, onAction: (SiteCheckAction) -> Unit, modifier: Modifier = Modifier) {
    val page = rememberWebPageState()
    val currentOnAction by rememberUpdatedState(onAction)
    val leave = { currentOnAction(SiteCheckAction.Leave) }
    val events = remember { WebPageEvents({ _, _ -> }, {}, leave) }
    val title = stringResource(R.string.webview_site_check_title, state.url.toUri().host.orEmpty())

    LaunchedEffect(page) {
        while (true) {
            delay(LOOK_EVERY)
            page.content()?.let { (url, html) -> currentOnAction(SiteCheckAction.PageRead(url, html)) }
        }
    }

    NrScreen(NrFrame.Detail(NrTopBarSpec(title, leave, closing = true) { ReloadButton(page) }), modifier) { padding ->
        WebPage(page, state, events, Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
private fun ReloadButton(page: WebPageState) = NrIconButton(NrIconButtonSpec(
    stringResource(R.string.kit_page_refresh_label), Icons.Outlined.Refresh,
    state = if (page.loading) NrButtonStatus.Loading else NrButtonStatus.Ready), page::reload)
