package com.novelrealm.mobile.core.designsystem.social

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.platform.ViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.haptics.NrHaptics
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics

private const val HEART_HOLD_MILLIS = 450L

internal enum class NrLikeTarget { Heart, SelectableText }

// Leave double taps to the article while keeping text selection on hold and longer accessibility timeouts.
@Composable
internal fun NrLikeTiming(target: NrLikeTarget, content: @Composable () -> Unit) {
    val platform = LocalViewConfiguration.current
    val settings = remember(platform, target) {
        object : ViewConfiguration by platform {
            override val doubleTapTimeoutMillis =
                if (target == NrLikeTarget.SelectableText) 0L else platform.doubleTapTimeoutMillis
            override val longPressTimeoutMillis = if (target == NrLikeTarget.Heart) {
                maxOf(HEART_HOLD_MILLIS, platform.longPressTimeoutMillis)
            } else platform.longPressTimeoutMillis
        }
    }

    CompositionLocalProvider(LocalViewConfiguration provides settings, content = content)
}

@Stable
internal class NrLikeGesture(private val haptics: NrHaptics) {
    var bursts by mutableIntStateOf(0)
        private set

    fun doubleTap(liked: Boolean, add: () -> Unit): () -> Unit = {
        if (!liked) add()
        bursts++
        haptics.confirm()
    }
}

@Composable
internal fun rememberLikeGesture(id: Long): NrLikeGesture {
    val haptics = rememberNrHaptics()

    return remember(id, haptics) { NrLikeGesture(haptics) }
}

@Composable
internal fun likeAction(liked: Boolean, onDoubleTap: (() -> Unit)?): CustomAccessibilityAction? {
    if (liked || onDoubleTap == null) return null

    return CustomAccessibilityAction(stringResource(R.string.ui_post_like_description)) {
        onDoubleTap()
        true
    }
}

@Composable
internal fun Modifier.likeGestures(onDoubleTap: (() -> Unit)?, onLongPress: (() -> Unit)?,
    onPress: ((Boolean) -> Unit)? = null): Modifier {
    if (onDoubleTap == null && onLongPress == null) return this

    val twice by rememberUpdatedState(onDoubleTap)
    val hold by rememberUpdatedState(onLongPress)
    val press by rememberUpdatedState(onPress)
    val likes = onDoubleTap != null
    val menu = onLongPress != null

    return pointerInput(likes, menu) {
        detectTapGestures(
            onPress = {
                press?.invoke(true)

                try {
                    tryAwaitRelease()
                } finally {
                    press?.invoke(false)
                }
            },
            onDoubleTap = if (likes) ({ twice?.invoke() }) else null,
            onLongPress = if (menu) ({ hold?.invoke() }) else null,
        )
    }
}
