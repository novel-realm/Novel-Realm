package com.novelrealm.mobile.core.data.card.prints.work

import androidx.work.ExistingWorkPolicy
import androidx.work.WorkRequest
import org.junit.Assert.assertEquals
import org.junit.Test

class CardWorkerTest {
    @Test
    fun settingThePhoneBackOneHourDoesNotStrandTheFirstRetry() {
        val wait = WorkRequest.DEFAULT_BACKOFF_DELAY_MILLIS + 3_600_000L

        assertEquals(ExistingWorkPolicy.REPLACE, CardWorker.resumePolicy(1, wait))
    }

    @Test
    fun returningToTheAppKeepsNormalRetriesAndTheirBackoff() {
        val initial = WorkRequest.DEFAULT_BACKOFF_DELAY_MILLIS

        assertEquals(ExistingWorkPolicy.KEEP, CardWorker.resumePolicy(0, 0L))
        assertEquals(ExistingWorkPolicy.KEEP, CardWorker.resumePolicy(1, initial))
        assertEquals(ExistingWorkPolicy.KEEP, CardWorker.resumePolicy(2, initial * 2))
        assertEquals(ExistingWorkPolicy.KEEP, CardWorker.resumePolicy(50, WorkRequest.MAX_BACKOFF_MILLIS))
    }
}
