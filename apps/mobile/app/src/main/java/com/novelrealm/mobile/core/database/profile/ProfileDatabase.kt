package com.novelrealm.mobile.core.database.profile

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import app.cash.sqldelight.db.SqlDriver
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.driver.DatabaseOpener
import com.novelrealm.mobile.core.database.driver.databaseOf
import com.novelrealm.mobile.core.database.trace.TraceSection
import com.novelrealm.mobile.core.database.trace.traced
import com.novelrealm.mobile.core.database.write.Hlc
import com.novelrealm.mobile.core.database.write.HlcSnapshot
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A read or a write asked of a profile's database once a switch of profile closed it, by a caller that still held its
 * session, such as a screen of the former profile. A cancellation: that caller's coroutine ends without a crash, as the
 * task starts again on the other profile's screens.
 */
class ProfileClosedException(key: ProfileKey) : CancellationException("The database of profile ${key.name} is closed")

/**
 * The database of the profile open on the device, with its clock and the id of the device in it. [generation] grows
 * at every open: a job that started under one generation checks it before each transaction and stops once another
 * profile is open.
 *
 * Every read and write runs inside [use], which counts it: the switch [retire]s the session, after which [use] throws
 * [ProfileClosedException], and closes the driver once the last one running returned, so that no statement ever meets
 * a closed connection.
 */
class ProfileSession internal constructor(
    val key: ProfileKey,
    val generation: Long,
    val database: Database,
    val hlc: Hlc,
    val deviceId: String,
    internal val driver: SqlDriver,
) {

    private val running = MutableStateFlow(0)

    // Read and written under the lock of this session, with the count of [running] it guards.
    private var retired = false

    /**
     * Runs [block] while the database stays open. A call nested in another of the same session, such as a read inside
     * a write transaction, runs inside the outer one.
     */
    internal suspend fun <T> use(block: suspend () -> T): T {
        if (currentCoroutineContext()[InUse]?.session === this) return block()

        if (!tryAcquire()) throw ProfileClosedException(key)

        return try {
            withContext(InUse(this)) { block() }
        } finally {
            running.update { it - 1 }
        }
    }

    /** Refuses any new [use] and returns once none runs. */
    internal suspend fun retire() {
        synchronized(this) { retired = true }

        running.first { it == 0 }
    }

    private fun tryAcquire(): Boolean = synchronized(this) {
        if (!retired) running.update { it + 1 }

        !retired
    }

    /** Marks the coroutine of a job that started on [session] and never goes on with another. */
    internal class Bound(val session: ProfileSession) : AbstractCoroutineContextElement(Bound) {
        companion object Key : CoroutineContext.Key<Bound>
    }

    /** Marks the coroutine of a [use], so that the calls nested in it reuse it. */
    internal class InUse(val session: ProfileSession) : AbstractCoroutineContextElement(InUse) {
        companion object Key : CoroutineContext.Key<InUse>
    }
}

/**
 * Holds the one profile database open at a time. It opens the file at the start of a session, off the main thread,
 * and closes it before opening another; the reads and writes of the app wait for the first open, and those that start
 * during a switch wait for the next.
 */
class ProfileDatabase(
    private val opener: DatabaseOpener,
    private val identity: DeviceIdentity,
    private val io: CoroutineContext,
    private val log: (String) -> Unit = {},
) {

    private val mutex = Mutex()
    private val state = MutableStateFlow<ProfileSession?>(null)
    private var generations = 0L

    val session: StateFlow<ProfileSession?> = state.asStateFlow()

    suspend fun current(): ProfileSession = state.filterNotNull().first()

    /**
     * The session a read or a write runs on: the one its caller already uses or is bound to, else the one open, as
     * [current].
     */
    internal suspend fun forUse(): ProfileSession {
        val caller = currentCoroutineContext()

        return caller[ProfileSession.InUse]?.session ?: caller[ProfileSession.Bound]?.session ?: current()
    }

    fun isCurrent(generation: Long): Boolean = state.value?.generation == generation

    suspend fun open(profile: ProfileKey): ProfileSession = withContext(io) {
        mutex.withLock {
            state.value?.takeIf { it.key == profile }
                ?: traced(TraceSection.DatabaseOpen) { openAfterClosing(profile) }
        }
    }

    suspend fun close() = withContext(io) {
        mutex.withLock { closeCurrent() }
    }

    private suspend fun openAfterClosing(profile: ProfileKey): ProfileSession {
        closeCurrent()

        val started = TimeSource.Monotonic.markNow()
        val driver = opener.open(profile.fileName)
        val database = databaseOf(driver)
        val deviceId = identity.ensure(database, profile)

        describe(database, profile)

        val session = ProfileSession(profile, ++generations, database, Hlc(clockOf(database)), deviceId, driver)

        log("Opened ${profile.fileName} in ${started.elapsedNow().inWholeMilliseconds} ms")
        state.value = session

        return session
    }

    /**
     * The next calls wait for the next profile at once; the reads and writes of this one already running finish on it,
     * and the driver closes after them.
     */
    private suspend fun closeCurrent() {
        val session = state.value ?: return

        state.value = null
        session.retire()
        session.driver.close()
    }

    private suspend fun describe(database: Database, profile: ProfileKey) {
        val meta = database.metaQueries

        when (profile) {
            ProfileKey.Local -> meta.setValue(MetaKeys.PROFILE_KIND, MetaKeys.KIND_LOCAL)
            is ProfileKey.Account -> database.transaction {
                meta.setValue(MetaKeys.PROFILE_KIND, MetaKeys.KIND_ACCOUNT)
                meta.setValue(MetaKeys.ACCOUNT_ID, profile.accountId.toString())
            }
        }
    }

    private suspend fun clockOf(database: Database): HlcSnapshot {
        val meta = database.metaQueries
        val last = meta.getValue(MetaKeys.LAST_HLC).awaitAsOneOrNull()?.toLongOrNull() ?: 0
        val offset = meta.getValue(MetaKeys.SERVER_CLOCK_OFFSET_MS).awaitAsOneOrNull()?.toLongOrNull() ?: 0

        return HlcSnapshot(last, offset)
    }
}
