package com.novelrealm.mobile.core.designsystem.notice

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import kotlin.math.roundToInt

/** How high the snackbars reach from the bottom of the screen, for what floats there to rise above them. */
@Stable
class NrNoticeTop {
    private val tops = mutableStateMapOf<Any, Int>()

    val height: Int get() = tops.values.maxOrNull() ?: 0

    internal fun report(host: Any, top: Int) {
        if (top == 0) tops.remove(host) else tops[host] = top
    }
}

/** Tells [notices] where the snackbar of the host under this modifier stands. */
@Composable
fun Modifier.reportsTo(notices: NrNoticeTop?): Modifier {
    if (notices == null) return this

    val host = remember { Any() }

    DisposableEffect(notices, host) { onDispose { notices.report(host, 0) } }

    return onGloballyPositioned {
        val top = it.findRootCoordinates().size.height - it.positionInRoot().y.roundToInt()

        notices.report(host, if (it.size.height == 0) 0 else top)
    }
}
