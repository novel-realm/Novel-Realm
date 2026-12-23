package com.novelrealm.mobile.core.data.liveburst

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlin.time.Duration

/** Gathers the values that arrive less than [quiet] apart, and emits them together once they pause. */
fun <T> Flow<T>.inBursts(quiet: Duration): Flow<Set<T>> = channelFlow {
    var burst = emptySet<T>()

    collectLatest { value ->
        burst = burst + value
        delay(quiet)
        send(burst)
        burst = emptySet()
    }
}
