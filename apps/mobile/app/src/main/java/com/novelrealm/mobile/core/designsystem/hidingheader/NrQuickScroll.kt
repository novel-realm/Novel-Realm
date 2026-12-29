package com.novelrealm.mobile.core.designsystem.hidingheader

import kotlin.math.abs

/** Mihon's 31 raw pixels at 60 Hz, measured across the actual interval between frames. */
private const val QUICK_PIXELS_PER_SECOND = 1_860.0
private const val NANOS_PER_SECOND = 1_000_000_000.0

// Each endpoint of an interpolated drag can be rounded by 1/1024 px, even at exactly the threshold.
private const val POSITION_ROUNDING_PX = 2.0 / 1024

internal class NrQuickScroll {
    private var previousFrame: Long? = null
    private var previousInput: Long? = null
    private var lastInput: Long? = null
    private var distance = 0f
    private var pending = false
    var flingVelocity = 0f

    /** Several input events can move the page in one frame. Only the first needs to request a frame. */
    fun moved(pixels: Float, userInput: Boolean, inputNanos: Long? = null): Boolean {
        // A delayed fling step may span several frames, but the fling can only slow down from its release.
        if (pixels == 0f || !userInput && abs(flingVelocity) <= QUICK_PIXELS_PER_SECOND) return false

        distance += pixels
        lastInput = if (userInput) inputNanos else null

        val needsFrame = !pending
        pending = true

        return needsFrame
    }

    /** Ends the frame, and says whether the page moved quickly during it. */
    fun endFrame(frameNanos: Long): Boolean {
        // Android can batch more than one frame of input into a single frame of a drag.
        val frameInterval = frameNanos - (previousFrame ?: frameNanos)
        val inputInterval = lastInput?.let { it - (previousInput ?: it) } ?: 0L
        val elapsed = maxOf(frameInterval, inputInterval)
        val pixels = abs(distance)

        previousFrame = frameNanos
        previousInput = lastInput
        distance = 0f
        pending = false

        return frameInterval > 0 && pixels > elapsed * QUICK_PIXELS_PER_SECOND / NANOS_PER_SECOND + POSITION_ROUNDING_PX
    }
}
