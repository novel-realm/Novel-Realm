package com.novelrealm.mobile.core.ui.lifecycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * A request to a page already open to read itself again, such as the tap on a notification that leads to it: [asked]
 * holds until the page has [heard] it.
 */
class ReadAgain(val asked: StateFlow<Boolean>, val heard: () -> Unit) {
    companion object {
        val Never = ReadAgain(MutableStateFlow(false)) {}
    }
}

/** Runs [read] once per request of [readAgain]. One that comes while the page is [busy] waits for the end of it. */
@Composable
fun ReadAgainEffect(readAgain: ReadAgain, busy: Boolean, read: () -> Unit) {
    val asked by readAgain.asked.collectAsStateWithLifecycle()
    val latest by rememberUpdatedState(read)

    SideEffect(asked, busy) {
        if (asked && !busy) {
            readAgain.heard()
            latest()
        }
    }
}
