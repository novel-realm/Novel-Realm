package com.novelrealm.mobile.core.designsystem.notice

import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeCallbacks
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeInput
import com.novelrealm.mobile.core.designsystem.gesture.swipeThreshold
import com.novelrealm.mobile.core.designsystem.gesture.watchSwipe
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.platformMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.text.resolve
import kotlin.math.abs
import kotlinx.coroutines.delay

/** Material owns presentation and default expiry. The queue associates the result with one operation. */
@Composable
fun NrSnackbarHost(queue: NrNoticeQueue, modifier: Modifier = Modifier, motion: NrMotion = platformMotion()) {
    val host = remember { SnackbarHostState() }
    var completed by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    val onResult by rememberUpdatedState(queue.onResult)
    SideEffect {
        val retained = completed.filter { id -> queue.pending.any { it.id == id } }

        if (retained.size != completed.size) completed = retained
    }

    LeaveEffect(queue, completed)

    val notice = queue.next(completed)

    if (notice != null) {
        val message = notice.message.resolve()
        val action = notice.actionLabel?.resolve()

        val duration = if (notice.indefinite || notice.timeoutMillis != null) SnackbarDuration.Indefinite
            else SnackbarDuration.Short

        LaunchedEffect(notice, message, action) {
            val result = host.showSnackbar(message, action, withDismissAction = notice.withDismissAction,
                duration = duration)

            completed = completed + notice.id
            onResult(notice.id, if (result == SnackbarResult.ActionPerformed) NrNoticeResult.Performed
                else NrNoticeResult.Dismissed)
        }
    }

    SnackbarHost(host, modifier) { data ->
        ExpiryEffect(data, host, notice?.timeoutMillis)
        Snackbar(data, Modifier.noticeSwipe(motion, data::dismiss),
            actionOnNewLine = LocalDensity.current.fontScale > 1f)
    }
}

@Composable
private fun ExpiryEffect(data: SnackbarData, host: SnackbarHostState, timeout: Long?) {
    val accessibility = LocalAccessibilityManager.current

    LaunchedEffect(data, timeout) {
        if (timeout != null && host.currentSnackbarData === data) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(timeout, containsText = true,
                containsControls = data.visuals.actionLabel != null) ?: timeout)
            data.dismiss()
        }
    }
}

/** Ends the notices that end with their screen when it is left or the app goes behind, which a rotation is not. */
@Composable
private fun LeaveEffect(queue: NrNoticeQueue, completed: List<String>) {
    val shown by rememberUpdatedState(queue)
    val ended by rememberUpdatedState(completed)
    val activity = LocalActivity.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    DisposableEffect(activity, lifecycle) {
        val end = {
            if (activity?.isChangingConfigurations != true) {
                shown.pending.filter { it.endsWithScreen && it.id !in ended }
                    .forEach { shown.onResult(it.id, NrNoticeResult.Dismissed) }
            }
        }

        // A retained screen passes through its stopped state while it opens: only one already resumed is left by it.
        var resumed = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumed = true

            if (event == Lifecycle.Event.ON_STOP && resumed) {
                resumed = false
                end()
            }
        }

        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            end()
        }
    }
}

@Composable
private fun Modifier.noticeSwipe(motion: NrMotion, onDismiss: () -> Unit): Modifier {
    val finish by rememberUpdatedState(onDismiss)
    var distance by remember { mutableFloatStateOf(0f) }
    val offset by animateFloatAsState(distance, if (distance == 0f) motion.controlSpring() else snap(),
        label = "notice swipe")

    return pointerInput(Unit) {
        watchSwipe(NrSwipeInput(1f, 0, 0) { true }, NrSwipeCallbacks(
            onMove = { distance = it },
            onRelease = {
                val threshold = swipeThreshold(size.width.toFloat(), NrSize.twoLineRow.toPx())

                if (abs(distance) >= threshold) finish()
            },
            onCancel = { distance = 0f },
        ))
    }.graphicsLayer { translationX = offset }
}
