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
 * app/src/main/java/eu/kanade/tachiyomi/ui/webview/WebViewViewModel.kt
 * Modified for Novel Realm.
 */
package com.novelrealm.mobile.feature.webview.page

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.sitenetwork.images.SourceClients
import com.novelrealm.mobile.core.sitenetwork.images.webViewHeaders
import com.novelrealm.mobile.core.ui.backstack.toRoute
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Mihon's WebView ViewModel: the page opens with the headers of its source, or of the source whose site is at its
 * address when none is named, and « Clear cookies » clears those of the site shown.
 */
internal class WebViewViewModel(handle: SavedStateHandle, sources: SourceClients,
    private val browsing: SiteBrowsingStore) : ViewModel() {

    private val route: WebViewRoute = handle.toRoute()
    private val state = MutableStateFlow(WebViewUiState(route, route.url, route.title, browsing.userAgent()))

    val uiState: StateFlow<WebViewUiState> = state.asStateFlow()

    init {
        viewModelScope.launch {
            val headers = sources.webViewHeaders(route.url, route.sourceId)

            state.update { it.copy(headers = headers) }
        }
    }

    fun onAction(action: WebViewAction) {
        when (action) {
            is WebViewAction.PageChanged -> state.update { it.copy(url = action.url, title = action.title ?: it.title) }
            is WebViewAction.PageChecked -> state.update { it.copy(challenge = action.challenge) }
            WebViewAction.ClearCookies -> browsing.clearCookies(state.value.url)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                WebViewViewModel(createSavedStateHandle(), container.sourceClients, container.siteBrowsingStore)
            }
        }
    }
}
