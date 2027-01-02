package com.novelrealm.mobile.feature.explore.extensions

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Each screen keeps its own progress and notices, even when both ask the same repositories. */
internal class ExtensionRefresh(private val scope: CoroutineScope, private val request: suspend () -> Boolean) {
    private val refreshing = MutableStateFlow(false)
    private val pending = MutableStateFlow<List<NrNotice>>(emptyList())

    val busy = refreshing.asStateFlow()
    val notices = pending.asStateFlow()

    fun start() {
        if (!refreshing.compareAndSet(false, true)) return

        scope.launch {
            try {
                if (!request()) failed(UiText.Resource(R.string.explore_extensions_refresh_failed_message))
            } finally {
                refreshing.value = false
            }
        }
    }

    fun failed(message: UiText) {
        pending.update { it + NrNotice(UUID.randomUUID().toString(), message) }
    }

    fun shown(id: String) {
        pending.update { notices -> notices.filterNot { it.id == id } }
    }
}
