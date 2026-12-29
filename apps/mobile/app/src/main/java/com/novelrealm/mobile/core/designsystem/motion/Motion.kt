package com.novelrealm.mobile.core.designsystem.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

@Composable
fun rememberReducedMotion(owner: NrAppearance = materialAppearance()): Boolean = owner.motion != NrMotion.Full

/**
 * Whether an endless animation, a pulse or a spinner, may run: with full motion, and while its screen is started. A
 * screen kept composed under another one is stopped, and a loop there would wake every frame for nobody.
 */
@Composable
fun loopsAnimations(owner: NrAppearance = materialAppearance()): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()

    return owner.motion == NrMotion.Full && state.isAtLeast(Lifecycle.State.STARTED)
}

fun <T> responsiveSpring(reducedMotion: Boolean): AnimationSpec<T> =
    (if (reducedMotion) NrMotion.Instant else NrMotion.Full).controlSpring()

@Composable
fun rememberEntrance(arriving: Boolean, owner: NrAppearance = materialAppearance()): Animatable<Float, *> {
    val motion = owner.motion
    val entrance = remember { Animatable(if (arriving && motion == NrMotion.Full) 0f else 1f) }

    LaunchedEffect(motion) { entrance.animateTo(1f, motion.controlSpring()) }

    return entrance
}
