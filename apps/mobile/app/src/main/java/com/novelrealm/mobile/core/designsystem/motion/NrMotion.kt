package com.novelrealm.mobile.core.designsystem.motion

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration

private const val POP_DAMPING = 0.6f

private const val FOLLOW_DAMPING = 0.86f

private const val ANCHORED_STIFFNESS = 520f

enum class NrMotion {
    Full, Reduced, Instant;

    val animated: Boolean get() = this != Instant

    val decorated: Boolean get() = this == Full

    fun <T> effect(duration: Int = Duration.normal): FiniteAnimationSpec<T> = when (this) {
        Full -> tween(duration, easing = Curve.standard)
        Reduced -> tween(Duration.fast, easing = Curve.standard)
        Instant -> snap()
    }

    internal val scheme: MotionScheme by lazy { if (this == Full) MotionScheme.expressive() else QuietMotion(this) }

    fun <T> controlSpring(): AnimationSpec<T> = scheme.fastSpatialSpec()

    fun <T> sheetSpring(): AnimationSpec<T> = scheme.slowSpatialSpec()

    fun <T> selectionSpring(): AnimationSpec<T> = scheme.defaultSpatialSpec()

    /** An element that springs into place beside an anchor, a selection or a caret, and overshoots once. */
    fun <T> popSpring(): FiniteAnimationSpec<T> = if (this == Full) spring(POP_DAMPING, ANCHORED_STIFFNESS) else snap()

    /** An element that keeps up with a moving anchor without bouncing. */
    fun <T> followSpring(): AnimationSpec<T> = if (this == Full) spring(FOLLOW_DAMPING, ANCHORED_STIFFNESS) else snap()

    /** Return a dragged surface to rest without crossing its origin. */
    fun <T> returnSpring(): AnimationSpec<T> =
        if (decorated) spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium) else snap()

    /** A surface that takes another height, as a sheet at its next step, without passing it. */
    fun <T> resizeSpring(): FiniteAnimationSpec<T> = if (decorated) settleSpring() else snap()

    companion object {
        fun fromScale(scale: Float): NrMotion = when {
            scale <= 0f -> Instant
            scale < 1f -> Reduced
            else -> Full
        }
    }
}

/** Reduced motion permits a brief change of colour or opacity. Neither quiet mode moves controls. */
private class QuietMotion(val policy: NrMotion) : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = snap()

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = policy.effect()

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = policy.effect()

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = policy.effect()
}

@Composable
internal fun systemMotion(): NrMotion {
    val resolver = LocalContext.current.contentResolver
    val setting = Settings.Global.ANIMATOR_DURATION_SCALE

    fun readScale() = Settings.Global.getFloat(resolver, setting, 1f)

    var scale by remember(resolver) { mutableFloatStateOf(readScale()) }

    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                scale = readScale()
            }
        }

        resolver.registerContentObserver(Settings.Global.getUriFor(setting), false, observer)
        scale = readScale()
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    return NrMotion.fromScale(scale)
}

@Composable
internal fun platformMotion(): NrMotion {
    val theme = MaterialTheme.motionScheme

    if (theme is QuietMotion) return theme.policy

    val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor ?: 1f

    return NrMotion.fromScale(scale)
}

/** Settle a list row or header at its resting offset without bouncing past its neighbours. */
internal fun <T> settleSpring(threshold: T? = null): FiniteAnimationSpec<T> =
    spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow, threshold)
