package com.novelrealm.mobile.feature.reader.readtime

import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource

/** How long a page nobody moves still counts as read. */
private val IDLE_LIMIT = 5.minutes

/**
 * The time spent reading while the reader is on the screen: up to [IDLE_LIMIT] past the last movement of the page, and
 * none while a panel covers the text. Opening the page and closing a panel are movements.
 */
class ReadTimer(private val source: TimeSource.WithComparableMarks = TimeSource.Monotonic) {

    private var read = Duration.ZERO
    private var running = false
    private var covered = false

    /** Until when the time counts, the time before [counted] being in [read] already. */
    private var limit: ComparableTimeMark = source.markNow()
    private var counted: ComparableTimeMark = limit

    /** Starts a new time from zero. */
    fun start() {
        running = true
        read = Duration.ZERO
        resume()
    }

    /** Stops the timer, and gives the time read since it started; null when it was stopped. */
    fun stop(): Duration? {
        if (!running) return null

        count()
        running = false

        return read
    }

    /** The member touched the page, or the page moved. */
    fun onMoved() {
        count()
        resume()
    }

    /** A panel opened over the text, or the last one closed. */
    fun onCovered(covered: Boolean) {
        count()
        this.covered = covered
        resume()
    }

    private fun resume() {
        counted = source.markNow()
        limit = counted + IDLE_LIMIT
    }

    /** Adds the time since the last event, short of the limit and of any panel. */
    private fun count() {
        if (running && !covered) read += minOf(source.markNow(), limit) - counted
    }
}
