package com.novelrealm.mobile.feature.reader.live

import com.novelrealm.client.model.SourceKind
import com.novelrealm.mobile.core.data.live.DiscussionChange
import com.novelrealm.mobile.core.data.liveburst.inBursts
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
import kotlin.time.Duration.Companion.milliseconds

/** A burst of changes, a quarrel of votes say, is waited out this long, then refetched once. */
internal val LIVE_QUIET_PERIOD = 500.milliseconds

/** The stream outlives a rotation of the screen, and closes this long after the reader leaves the app. */
internal const val LIVE_STOP_DELAY_MILLIS = 5_000L

/** The block a change of the whole chapter stands for: any of them. */
internal val ANY_BLOCK: Int? = null

/**
 * Follows the [changes] of [kind] while a reader panel is shown, that is while its state is collected: [watchers] is
 * the subscription count of that state, which `collectAsStateWithLifecycle` holds only while the screen is started.
 * [onChanged] receives the blocks that changed, gathered over a quiet period. After a pause it receives [ANY_BLOCK]
 * first, the changes made in the meantime being unknown.
 */
internal fun CoroutineScope.followDiscussion(
    changes: Flow<DiscussionChange>,
    kind: SourceKind,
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
        changes.filter { it.kind == kind }.map { it.blockIndex }.inBursts(LIVE_QUIET_PERIOD).collect { onChanged(it) }
    }
}

/** Runs [action] each time a panel whose state has [watchers] shows again after another screen covered it. */
internal fun CoroutineScope.onReturn(watchers: StateFlow<Int>, action: () -> Unit): Job = launch {
    watchers.map { it > 0 }.distinctUntilChanged().filter { it }.drop(1).collect { action() }
}
