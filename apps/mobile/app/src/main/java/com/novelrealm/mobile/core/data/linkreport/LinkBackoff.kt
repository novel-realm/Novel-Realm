package com.novelrealm.mobile.core.data.linkreport

import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * When a novel the link lane could not report goes again: a failure for now (the network, a site that failed) waits
 * twice as long at each attempt, from a minute up to six hours; a refusal of the server waits a day. A limit of the
 * server waits the time it answers instead.
 */
internal object LinkBackoff {
    private val FIRST = 1.minutes
    private val LONGEST = 6.hours
    private val REFUSED = 1.days
    private const val LAST_DOUBLING = 9L

    fun later(now: Instant, attempts: Long): Instant {
        val doublings = attempts.coerceIn(0, LAST_DOUBLING).toInt()

        return now + minOf(FIRST * (1 shl doublings), LONGEST)
    }

    fun refused(now: Instant): Instant = now + REFUSED
}
