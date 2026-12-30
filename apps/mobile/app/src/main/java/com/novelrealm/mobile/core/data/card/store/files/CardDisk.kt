package com.novelrealm.mobile.core.data.card.store.files

import com.novelrealm.mobile.core.data.card.store.archive.CardMigration
import com.novelrealm.mobile.core.database.write.KeyedLocks
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal class CardDisk(
    val files: CardFiles,
    val owner: Long,
    val io: CoroutineDispatcher,
    private val name: (Int) -> String,
    private val current: () -> Boolean,
) {
    private class Signal {
        val version = MutableStateFlow(0L)
        var readers = 0
    }

    private val signals = mutableMapOf<String, Signal>()
    private var migrated = false

    @Volatile
    private var closed = false

    val active: Boolean get() = !closed && current()

    fun close() {
        closed = true
        synchronized(signals) { signals.values.forEach { it.version.update { value -> value + 1 } } }
    }

    fun <T> observe(key: String, read: suspend () -> T): Flow<T> = flow {
        val signal = synchronized(signals) { signals.getOrPut(key, ::Signal).also { it.readers++ } }

        try {
            emitAll(signal.version.map { read() }.distinctUntilChanged())
        } finally {
            synchronized(signals) {
                if (--signal.readers == 0) signals.remove(key)
            }
        }
    }

    suspend fun <T> access(block: CardFiles.() -> T): T? = withContext(io) {
        try {
            writes.withLock(owner) {
                if (!active) return@withLock null

                if (!migrated) {
                    CardMigration(files, name).run()
                    migrated = true
                }

                files.block().takeIf { active }
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    fun changed(key: String) {
        synchronized(signals) { signals[key]?.version?.update { it + 1 } }
    }

    companion object {
        const val SETTINGS = "settings"
        const val STYLES = "styles"
        private val writes = KeyedLocks<Long>()

        suspend fun erase(files: CardFiles, id: Long) {
            writes.withLock(id) {
                if (!files.root.deleteRecursively() || !files.cache.deleteRecursively()) {
                    throw IOException("Card files could not be erased")
                }
            }
        }
    }
}
