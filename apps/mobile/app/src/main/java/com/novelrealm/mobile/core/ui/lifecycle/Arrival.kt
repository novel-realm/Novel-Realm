package com.novelrealm.mobile.core.ui.lifecycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The item a page is opened for, such as the reply a notification names under a post: [asked] holds its id until the
 * page has [heard] it, once, whether the page opens or was open already.
 */
class Arrival(val asked: StateFlow<Long?>, val heard: () -> Unit) {
    companion object {
        val None = Arrival(MutableStateFlow(null)) {}
    }
}

/** Runs [reach] with the item [arrival] asks for, once the page is [ready] to show it. */
@Composable
fun ArrivalEffect(arrival: Arrival, ready: Boolean, reach: (Long) -> Unit) {
    val asked by arrival.asked.collectAsStateWithLifecycle()
    val latest by rememberUpdatedState(reach)

    SideEffect(asked, ready) {
        asked?.takeIf { ready }?.let { id ->
            arrival.heard()
            latest(id)
        }
    }
}
