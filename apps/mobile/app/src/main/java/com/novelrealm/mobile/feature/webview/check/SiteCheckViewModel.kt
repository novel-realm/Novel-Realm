package com.novelrealm.mobile.feature.webview.check

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.sitenetwork.SiteBrowsingStore
import com.novelrealm.mobile.core.sitenetwork.checks.MemberCheckStore
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The check a site asks the member for, which closes by itself once they passed it. */
internal class SiteCheckViewModel(
    private val memberCheckStore: MemberCheckStore,
    browsing: SiteBrowsingStore,
) : ViewModel() {

    val uiState: StateFlow<SiteCheckUiState> = memberCheckStore.shown.map { shown ->
        SiteCheckUiState(shown?.check?.let { checkPage(it.url.toString(), it.userAgent ?: browsing.userAgent()) })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SiteCheckUiState())

    fun onAction(action: SiteCheckAction) {
        val shown = memberCheckStore.shown.value ?: return

        when (action) {
            is SiteCheckAction.PageRead -> viewModelScope.launch { shown.onPage(action.url, action.html) }
            SiteCheckAction.Leave -> shown.leave()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                SiteCheckViewModel(container.memberCheckStore, container.siteBrowsingStore)
            }
        }
    }
}
