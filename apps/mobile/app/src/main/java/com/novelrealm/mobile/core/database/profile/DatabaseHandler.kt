package com.novelrealm.mobile.core.database.profile

import app.cash.sqldelight.Query
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.driver.QueryRunner
import com.novelrealm.mobile.core.database.driver.subscribeToList
import com.novelrealm.mobile.core.database.driver.subscribeToOne
import com.novelrealm.mobile.core.database.driver.subscribeToOneOrNull
import com.novelrealm.mobile.core.database.write.DirtySignal
import com.novelrealm.mobile.core.database.write.WriteScope
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

/**
 * The one way the repositories reach the open profile's database: reads and writes on [io], never on the caller's
 * thread, and flows of queries that run again whenever a table they read changes. [write] is the funnel of every write
 * transaction: it persists the profile's clock once if the transaction took a stamp or observed one, and tells the
 * sync after the commit when the transaction left rows to push.
 *
 * Each read and write holds its profile's database open while it runs (see [ProfileSession]). A flow keeps the profile
 * it started on: once a switch closed that one, its next run throws [ProfileClosedException], which cancels the
 * screen of the former profile that collects it rather than showing it the rows of the other.
 */
class DatabaseHandler(
    private val profiles: ProfileDatabase,
    internal val io: CoroutineContext,
    private val signal: DirtySignal = DirtySignal.NONE,
) {

    suspend fun session(): ProfileSession = profiles.current()

    /** The session of the profile open, null while none is, as a switch of profile closes one and opens the other. */
    val sessions: StateFlow<ProfileSession?> get() = profiles.session

    /**
     * Runs [block] on the profile open now and on no other: once a switch closed that one, the next read or write of
     * [block] throws [ProfileClosedException] rather than reach the database of the next, where an id names another
     * row. It is for a job that waits for the network between two of them, and it delays no switch meanwhile.
     */
    suspend fun <T> onProfileOpen(block: suspend (ProfileKey) -> T): T {
        val session = profiles.forUse()

        return withContext(ProfileSession.Bound(session)) { block(session.key) }
    }

    suspend fun <T> await(block: suspend Database.() -> T): T = withContext(io) {
        val session = profiles.forUse()

        session.use { session.database.block() }
    }

    fun <T : Any> subscribeToList(query: Database.() -> Query<T>): Flow<List<T>> = flow {
        val session = profiles.forUse()

        emitAll(session.database.query().subscribeToList(session.runner(), io))
    }

    fun <T : Any> subscribeToOne(query: Database.() -> Query<T>): Flow<T> = flow {
        val session = profiles.forUse()

        emitAll(session.database.query().subscribeToOne(session.runner(), io))
    }

    fun <T : Any> subscribeToOneOrNull(query: Database.() -> Query<T>): Flow<T?> = flow {
        val session = profiles.forUse()

        emitAll(session.database.query().subscribeToOneOrNull(session.runner(), io))
    }

    suspend fun <T> write(block: suspend WriteScope.() -> T): T {
        val (result, dirty) = withContext(io) {
            val session = profiles.forUse()

            session.use {
                session.database.transactionWithResult {
                    val scope = WriteScope(session.database, session.hlc)
                    val value = scope.block()

                    if (scope.clockMoved) {
                        session.database.metaQueries.setValue(MetaKeys.LAST_HLC, session.hlc.last().toString())
                    }

                    value to scope.dirty
                }
            }
        }

        if (dirty) signal.dirty()

        return result
    }
}

private fun ProfileSession.runner() = object : QueryRunner {
    override suspend fun <R> run(read: suspend () -> R): R = use(read)
}
