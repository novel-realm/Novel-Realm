package com.novelrealm.mobile.feature.reader.quote.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.designsystem.motion.NrMotion

internal const val RESTING_GLOW = 0.3f

/** Read animation state during draw and layout to avoid recomposing chapter text on every frame. */
@Stable
internal class QuoteMotion {
    var level by mutableStateOf(NrMotion.Full)

    var origin: Offset? = null

    private var frame by mutableLongStateOf(0L)

    val presence = Animatable(0f)

    val reveal = Animatable(1f)

    val handles = Animatable(0f)

    val glow = Animatable(0f)

    val rise = Animatable(0f)

    val bloom = Animatable(1f)

    fun followGlide(): Long = frame

    fun advanceGlide(frameNanos: Long) {
        frame = frameNanos
    }
}
