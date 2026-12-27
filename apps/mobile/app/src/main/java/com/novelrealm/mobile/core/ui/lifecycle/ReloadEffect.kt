package com.novelrealm.mobile.core.ui.lifecycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

private val POLL_INTERVAL = 30.seconds

/**
 * The one way a screen reads its data again when the member comes back to it: [onStart] runs on each start of the
 * screen, back from another screen, from the background or after a rotation. With [returnsOnly], the first start is
 * left out, for a screen whose ViewModel loads in its init; the flag survives the screen leaving the composition while
 * another screen covers it.
 */
@Composable
fun ReloadEffect(returnsOnly: Boolean = false, onStart: () -> Unit) {
    var started by rememberSaveable { mutableStateOf(false) }
    val latest by rememberUpdatedState(onStart)

    LifecycleStartEffect(Unit) {
        if (started || !returnsOnly) latest()

        started = true
        onStopOrDispose {}
    }
}

@Composable
internal fun PollEffect(onResume: (returning: Boolean) -> Unit = {}, poll: () -> Unit) {
    val owner = LocalLifecycleOwner.current
    val resume by rememberUpdatedState(onResume)
    val check by rememberUpdatedState(poll)
    var returning by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            resume(returning)
            returning = true

            while (true) {
                delay(POLL_INTERVAL)
                check()
            }
        }
    }
}
