package com.novelrealm.mobile.core.designsystem.hidingheader

import android.os.Build
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.motionEventSpy
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

private const val NANOS_PER_MILLI = 1_000_000L

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun Modifier.nrQuickScroll(enabled: Boolean, onQuickScroll: () -> Unit): Modifier {
    val current = rememberUpdatedState(onQuickScroll.takeIf { enabled })
    val scope = rememberCoroutineScope()
    val connection = remember(scope) { QuickScrollConnection(scope, current) }

    return nestedScroll(connection).motionEventSpy { event ->
        connection.inputNanos = when {
            event.actionMasked != MotionEvent.ACTION_MOVE -> null
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> event.eventTimeNanos
            else -> event.eventTime * NANOS_PER_MILLI
        }
    }
}

private class QuickScrollConnection(
    private val scope: CoroutineScope,
    private val onQuickScroll: State<(() -> Unit)?>,
) : NestedScrollConnection {
    private val scroll = NrQuickScroll()
    var inputNanos: Long? = null

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (onQuickScroll.value == null) return Offset.Zero

        if (scroll.moved(consumed.y, source == NestedScrollSource.UserInput, inputNanos)) {
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                if (withFrameNanos(scroll::endFrame)) onQuickScroll.value?.invoke()
            }
        }

        return Offset.Zero
    }

    // Compose labels the movement of a fling as a side effect, just like a programmatic scroll.
    override suspend fun onPreFling(available: Velocity): Velocity {
        scroll.flingVelocity = available.y

        return Velocity.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        scroll.flingVelocity = 0f

        return Velocity.Zero
    }
}
