package com.novelrealm.mobile.core.database.profile

import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.driver.SubscriberGate
import java.nio.file.Files
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val CHANGED = "changed"

/** The reads and writes of the former profile while a switch closes its database and opens the next one's. */
@OptIn(ExperimentalCoroutinesApi::class)
class DatabaseHandlerSwitchTest {

    @Test
    fun aReadRunningAtTheSwitchFinishesOnItsProfileBeforeTheDatabaseCloses() = runTest {
        val (profiles, handler) = signedOut()
        val reading = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val read = async {
            handler.await {
                reading.complete(Unit)
                release.await()
                metaQueries.getValue(MetaKeys.PROFILE_KIND).awaitAsOne()
            }
        }

        reading.await()

        val switch = launch { profiles.open(ProfileKey.Account(42)) }

        runCurrent()

        val switchedDuringTheRead = switch.isCompleted

        release.complete(Unit)

        assertEquals(MetaKeys.KIND_LOCAL, read.await())

        switch.join()

        assertFalse(switchedDuringTheRead)
        assertEquals(ProfileKey.Account(42), profiles.current().key)
    }

    @Test
    fun aChangeHeldByTheGateOfAHiddenScreenEndsItsFlowOnceItsProfileClosed() = runTest {
        val (profiles, handler) = signedOut()
        val gate = SubscriberGate()
        val kind = handler.subscribeToOne { metaQueries.getValue(MetaKeys.PROFILE_KIND) }
            .stateIn(backgroundScope + gate, gate.whileSubscribed(5.seconds), null)
        val shown = backgroundScope.launch { kind.collect {} }

        runCurrent()
        shown.cancel()
        advanceTimeBy(6_000)
        handler.write { database.metaQueries.setValue(MetaKeys.PROFILE_KIND, CHANGED) }
        profiles.open(ProfileKey.Account(42))
        backgroundScope.launch { kind.collect {} }
        runCurrent()

        assertEquals(MetaKeys.KIND_LOCAL, kind.value)
        assertEquals(MetaKeys.KIND_ACCOUNT, handler.await { metaQueries.getValue(MetaKeys.PROFILE_KIND).awaitAsOne() })
    }

    @Test
    fun aReadNestedInAWriteRunningAtTheSwitchStaysOnTheWritesProfile() = runTest {
        val (profiles, handler) = signedOut()
        val writing = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val write = async {
            handler.write {
                writing.complete(Unit)
                release.await()
                handler.await { metaQueries.getValue(MetaKeys.PROFILE_KIND).awaitAsOne() }
            }
        }

        writing.await()

        val switch = launch { profiles.open(ProfileKey.Account(42)) }

        runCurrent()
        release.complete(Unit)

        assertEquals(MetaKeys.KIND_LOCAL, write.await())

        switch.join()

        assertEquals(ProfileKey.Account(42), profiles.current().key)
    }

    @Test
    fun aJobBoundToItsProfileWritesNothingInTheNextOne() = runTest {
        val (profiles, handler) = signedOut()
        val job = async {
            handler.onProfileOpen { profile ->
                profiles.open(ProfileKey.Account(42))
                handler.write { database.metaQueries.setValue(MetaKeys.PROFILE_KIND, profile.name) }
            }
        }

        job.join()

        assertTrue(job.getCompletionExceptionOrNull() is ProfileClosedException)
        assertEquals(MetaKeys.KIND_ACCOUNT, handler.await { metaQueries.getValue(MetaKeys.PROFILE_KIND).awaitAsOne() })
    }

    /** A database per profile in memory, the signed-out profile open, and the handler on it. */
    private suspend fun TestScope.signedOut(): Pair<ProfileDatabase, DatabaseHandler> {
        val io = UnconfinedTestDispatcher(testScheduler)
        val profiles = ProfileDatabase(
            opener = { JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).apply { Database.Schema.create(this).await() } },
            identity = DeviceIdentity(Files.createTempDirectory("devices").toFile()),
            io = io,
        )

        profiles.open(ProfileKey.Local)

        return profiles to DatabaseHandler(profiles, io)
    }
}
