// Adapted from Mihon (https://github.com/mihonapp/mihon), Apache License 2.0.
package com.novelrealm.mobile.feature.settings.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.download.work.DownloadQueueRepository
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MILLIS = 5_000L

internal class MoreViewModel(private val preferences: BasePreferences, queueRepository: DownloadQueueRepository) :
    ViewModel() {

    val uiState: StateFlow<MoreUiState> = combine(
        preferences.downloadedOnly.changes(),
        preferences.incognitoMode.changes(),
        summaryOf(queueRepository),
        ::MoreUiState,
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        MoreUiState(preferences.downloadedOnly.get(), preferences.incognitoMode.get()))

    fun onAction(action: MoreAction) {
        when (action) {
            is MoreAction.DownloadedOnly -> preferences.downloadedOnly.set(action.on)
            is MoreAction.PrivateReading -> preferences.incognitoMode.set(action.on)
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()

                MoreViewModel(container.basePreferences, container.downloads.queueRepository)
            }
        }
    }
}

/** The queue as Mihon's More screen sums it up: every chapter it holds, those in error too, and whether it runs. */
private fun summaryOf(queueRepository: DownloadQueueRepository): Flow<QueueSummary> =
    combine(queueRepository.queue, queueRepository.running) { queue, running ->
        QueueSummary(queue.size, paused = queue.isNotEmpty() && !running)
    }
