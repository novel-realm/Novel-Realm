package com.novelrealm.mobile.core.designsystem.keyboard

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.IntState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Hold the editor and its tools still while Android transfers the keyboard between windows. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun rememberDrawerKeyboard(active: Boolean, open: Boolean): IntState {
    val ime = WindowInsets.ime
    val target = WindowInsets.imeAnimationTarget
    val density = LocalDensity.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val inset = remember { mutableIntStateOf(0) }
    var held by inset

    LaunchedEffect(active, open, focused, density) {
        when {
            !active -> held = 0
            open -> snapshotFlow { ime.getBottom(density) }.collect { if (it > 0) held = it }
            focused && held > 0 -> {
                // The first insets can still describe the drawer. A hardware keyboard never starts a slide.
                val opening = withTimeoutOrNull(Duration.enter.toLong()) {
                    snapshotFlow { ime.getBottom(density) < target.getBottom(density) }.first { it }
                }

                if (opening != null) {
                    snapshotFlow { ime.getBottom(density) == target.getBottom(density) }.first { it }
                }

                held = 0
            }
        }
    }

    return inset
}

fun Modifier.drawerKeyboardPadding(inset: IntState) = windowInsetsPadding(WindowInsets(bottom = inset.intValue))
