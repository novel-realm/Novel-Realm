/*
 * Copyright 2015 Javier Tomás
 * Copyright 2024 Mihon Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Ported from Mihon (https://github.com/mihonapp/mihon) at commit 6770b88:
 * app/src/main/java/eu/kanade/presentation/webview/WebViewScreenContent.kt
 * app/src/main/java/eu/kanade/tachiyomi/ui/webview/WebViewScreen.kt
 * Modified for Novel Realm.
 */
package com.novelrealm.mobile.feature.webview.page

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.opening.openInBrowser
import com.novelrealm.mobile.core.ui.opening.sharePage
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenu
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuSpec
import com.novelrealm.mobile.core.designsystem.notice.showNrToast
import com.novelrealm.mobile.core.sitenetwork.webview.WebViewSupport
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed

/**
 * Mihon's WebView: a page of a site as its source opens it, to pass a Cloudflare check or sign in, whose cookies the
 * sources then send. The cross closes it; back and forward go through the page's history, as the system's back does.
 */
@Composable
internal fun WebViewScreen(navigation: WebViewNavigation, modifier: Modifier = Modifier,
    viewModel: WebViewViewModel = viewModel(factory = WebViewViewModel.Factory)) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val available = remember { WebViewSupport.isAvailable(context) }

    if (!available) {
        val title = stringResource(R.string.webview_unavailable_title)
        val message = stringResource(R.string.webview_unavailable_message)

        MoveWhenResumed(true) {
            context.showNrToast("$title. $message", long = true)
            navigation.onBack()
        }

        return
    }

    val page = rememberWebPageState()
    val crashMessage = stringResource(R.string.webview_crashed_message)
    val events = remember(viewModel, navigation, context, crashMessage) {
        WebPageEvents({ url, title -> viewModel.onAction(WebViewAction.PageChanged(url, title)) },
            { viewModel.onAction(WebViewAction.PageChecked(it)) }) {
            context.showNrToast(crashMessage, long = true)
            navigation.onBack()
        }
    }

    BackHandler(enabled = page.canGoBack) { page.back() }

    val bar = NrTopBarSpec(state.title ?: state.url, navigation.onBack, closing = true) {
        WebViewActions(page, state.url) { viewModel.onAction(WebViewAction.ClearCookies) }
    }

    NrScreen(NrFrame.Detail(bar), webViewFeedback(state), modifier) { padding ->
        if (state.headers != null) WebPage(page, state, events, Modifier.fillMaxSize().padding(padding))
    }
}

@Composable
private fun WebViewActions(page: WebPageState, url: String, onClearCookies: () -> Unit) {
    val context = LocalContext.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val actions = listOf(
        NrMenuItemSpec(stringResource(R.string.common_share), { context.sharePage(url) }),
        NrMenuItemSpec(stringResource(R.string.webview_open_in_browser_label), { context.openInBrowser(url) }),
        NrMenuItemSpec(stringResource(R.string.common_clear_cookies_label), onClearCookies),
    )

    NrIconButton(NrIconButtonSpec(stringResource(R.string.common_back), Icons.AutoMirrored.Outlined.ArrowBack,
        state = status(page.canGoBack)), page::back)
    NrIconButton(NrIconButtonSpec(stringResource(R.string.webview_forward_label),
        Icons.AutoMirrored.Outlined.ArrowForward, state = status(page.canGoForward)), page::forward)
    NrIconButton(NrIconButtonSpec(stringResource(R.string.kit_page_refresh_label), Icons.Outlined.Refresh,
        state = if (page.loading) NrButtonStatus.Loading else NrButtonStatus.Ready), page::reload)
    NrMenu(NrMenuSpec(expanded, actions), { expanded = false }) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_more_options_description),
            Icons.Outlined.MoreVert), { expanded = true })
    }
}

@Composable
private fun webViewFeedback(state: WebViewUiState): NrScreenFeedback {
    val challenge = NrMessage(stringResource(R.string.webview_cloudflare_title),
        stringResource(R.string.webview_cloudflare_message))

    return NrScreenFeedback(banner = challenge.takeIf { state.challenge })
}

private fun status(enabled: Boolean) = if (enabled) NrButtonStatus.Ready else NrButtonStatus.Disabled
