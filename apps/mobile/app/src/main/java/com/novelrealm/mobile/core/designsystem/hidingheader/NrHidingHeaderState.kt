package com.novelrealm.mobile.core.designsystem.hidingheader

import androidx.compose.animation.core.animate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.motion.settleSpring
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance

/**
 * A header that slides away with the finger and comes back with it, as X's: [offset] goes from 0, shown, to
 * `-heightPx`, hidden, by the distance scrolled. It never fades nor tints. While [pinned] says the list is at its top,
 * where the header covers nothing but the list's own padding, it stays shown. With [follows] false, for reduced
 * motion, it jumps between shown and hidden when the direction changes.
 */
@Stable
class NrHidingHeaderState(val heightPx: Float, val follows: Boolean = true) {
    var offset by mutableFloatStateOf(0f)
        private set

    var pinned: () -> Boolean = { false }

    /** Follows a scroll of [delta] pixels, negative when the content moves up. */
    fun follow(delta: Float) {
        offset = when {
            pinned() -> 0f
            follows -> (offset + delta).coerceIn(-heightPx, 0f)
            delta < 0f -> -heightPx
            delta > 0f -> 0f
            else -> offset
        }
    }

    /** Where the header rests once the finger left at [velocity]: hidden after a fling down, else the nearest end. */
    fun restingOffset(velocity: Float): Float = when {
        pinned() -> 0f
        velocity < -FLING -> -heightPx
        velocity > FLING -> 0f
        offset < -heightPx / 2 -> -heightPx
        else -> 0f
    }

    fun show() {
        offset = 0f
    }

    internal fun settleAt(value: Float) {
        offset = value.coerceIn(-heightPx, 0f)
    }

    private companion object {
        const val FLING = 300f
    }
}

@Composable
fun rememberNrHidingHeaderState(heightPx: Float): NrHidingHeaderState {
    val follows = materialAppearance().motion == NrMotion.Full

    val saver = Saver<NrHidingHeaderState, Float>(
        save = { if (it.heightPx > 0f) it.offset / it.heightPx else 0f },
        restore = { fraction -> NrHidingHeaderState(heightPx, follows).apply { settleAt(fraction * heightPx) } },
    )

    return rememberSaveable(heightPx, follows, saver = saver) { NrHidingHeaderState(heightPx, follows) }
}

/** Lets the scrolling content below drive [state], without taking any of its scroll. */
fun Modifier.nrHidingHeader(state: NrHidingHeaderState): Modifier = nestedScroll(HidingHeaderConnection(state))

private class HidingHeaderConnection(private val state: NrHidingHeaderState) : NestedScrollConnection {
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        state.follow(available.y)

        return Offset.Zero
    }

    override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        val target = state.restingOffset(consumed.y + available.y)

        if (!state.follows) state.settleAt(target)
        else if (target != state.offset) {
            animate(state.offset, target, animationSpec = settleSpring()) { value, _ ->
                state.settleAt(value)
            }
        }

        return Velocity.Zero
    }
}
