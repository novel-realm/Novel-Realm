package com.novelrealm.mobile.feature.reader.quote.toolbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest

private const val APPEAR_DELAY_MILLIS = 90L

/**
 * Store toolbar placement in chapter coordinates so scrolling follows the text without starting a placement animation.
 */
@Stable
internal class ToolbarMotion {
    val appearance = Animatable(0f)

    val position = Animatable(Offset.Zero, Offset.VectorConverter)

    var above by mutableStateOf(true)
        private set

    suspend fun show(visible: Boolean, policy: NrMotion) {
        when {
            !policy.decorated -> appearance.snapTo(if (visible) 1f else 0f)
            visible -> {
                delay(APPEAR_DELAY_MILLIS)
                appearance.animateTo(1f, policy.popSpring())
            }
            else -> appearance.animateTo(0f, policy.effect(Duration.fast))
        }
    }

    suspend fun follow(placements: Flow<ToolbarPlacement>, policy: NrMotion) {
        placements.collectLatest { placement ->
            above = placement.above

            if (appearance.value == 0f || !policy.decorated) {
                position.snapTo(placement.offset)
            } else {
                position.animateTo(placement.offset, policy.followSpring())
            }
        }
    }
}
