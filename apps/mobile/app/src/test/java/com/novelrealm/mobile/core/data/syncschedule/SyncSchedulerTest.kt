package com.novelrealm.mobile.core.data.syncschedule

import com.novelrealm.mobile.core.data.syncrun.FakeSyncServer
import com.novelrealm.mobile.core.data.syncrun.SyncDevice
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** When a sync that failed goes again, and what the triggers meanwhile do. */
class SyncSchedulerTest {

    @Test
    fun aFailedSyncWaitsApartSoThatOneAskedMeanwhileGoesAtOnce() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val work = RecordedSyncWork()
        val scheduler = SyncScheduler(work, phone.loop, phone.fixture.handler, backgroundScope, object : SyncHooks {})
        val profile = phone.loop.account?.name

        repeat(2) { attempt ->
            server.loseNextAnswer = true
            scheduler.runJob(profile, attempt)
        }

        assertEquals(listOf(30_000L to 1, 60_000L to 2), work.retries)

        scheduler.requestSync()

        assertEquals(1, work.syncs)
        assertEquals(2, work.retries.size)
    }
}
