package com.novelrealm.mobile.core.database.write

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One lock per key: two blocks of one key never overlap, while those of two keys run side by side. A lock lives only
 * while someone holds or awaits it.
 */
class KeyedLocks<K> {

    private val locks = HashMap<K, Held>()

    suspend fun <T> withLock(key: K, block: suspend () -> T): T {
        val held = synchronized(locks) { locks.getOrPut(key, ::Held).also { it.holders++ } }

        try {
            return held.mutex.withLock { block() }
        } finally {
            synchronized(locks) {
                held.holders--

                if (held.holders == 0) locks.remove(key)
            }
        }
    }

    /** How many keys have someone holding or awaiting their lock. */
    fun lockedCount(): Int = synchronized(locks) { locks.size }

    private class Held {
        val mutex = Mutex()
        var holders = 0
    }
}
