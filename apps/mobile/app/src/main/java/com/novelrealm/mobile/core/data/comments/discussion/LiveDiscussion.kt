package com.novelrealm.mobile.core.data.comments.discussion

import com.novelrealm.mobile.core.data.liveburst.inBursts
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

internal val LIVE_QUIET_PERIOD = 500.milliseconds

internal const val LIVE_STOP_DELAY_MILLIS = 5_000L

internal val ANY_BLOCK: Int? = null

/** After a pause the stream cannot replay missed events, so refresh every visible block. */
internal fun CoroutineScope.followDiscussion(
    changes: Flow<Int?>,
    watchers: StateFlow<Int>,
    onChanged: (Set<Int?>) -> Unit,
): Job = launch {
    var paused = false

    SharingStarted.WhileSubscribed(LIVE_STOP_DELAY_MILLIS).command(watchers).collectLatest { command ->
        if (command != SharingCommand.START) {
            paused = true

            return@collectLatest
        }

        if (paused) onChanged(setOf(ANY_BLOCK))
        changes.inBursts(LIVE_QUIET_PERIOD).collect { onChanged(it) }
    }
}

internal fun CoroutineScope.onReturn(watchers: StateFlow<Int>, action: () -> Unit): Job = launch {
    watchers.map { it > 0 }.distinctUntilChanged().filter { it }.drop(1).collect { action() }
}
