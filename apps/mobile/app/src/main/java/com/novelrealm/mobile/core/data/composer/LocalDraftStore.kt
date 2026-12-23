package com.novelrealm.mobile.core.data.composer

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

internal class LocalDraftStore(
    private val scope: CoroutineScope,
    private val root: () -> File,
    private val account: () -> Long?,
) {
    private var last: Job? = null

    /** A screen stays bound to its original owner through a late response or sign-out. */
    fun open(): DraftFolder? = account()?.let { owner -> DraftFolder(owner, { account() == owner }, this) }

    /** Deletes the drafts of [owner] after the writes already asked for, and returns once they are gone. */
    suspend fun erase(owner: Long) {
        enqueue(owner) { it.deleteRecursively() }.await()
    }

    /** What the disk holds under [name] for [owner] now, whatever still waits to be written. */
    internal fun stored(owner: Long, name: String): String? = read(File(File(root(), owner.toString()), name))

    /** A screen can close while its last keystroke or discard is still waiting to reach disk. */
    @Synchronized
    internal fun <T> enqueue(owner: Long, operation: (File) -> T): Deferred<T?> {
        val previous = last
        val task = scope.async {
            previous?.join()

            try {
                operation(File(root(), owner.toString()))
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }

        last = task
        task.invokeOnCompletion { synchronized(this) { if (last == task) last = null } }

        return task
    }
}

class DraftFolder internal constructor(
    internal val owner: Long,
    private val active: () -> Boolean,
    private val store: LocalDraftStore,
) {
    private val json = Json { ignoreUnknownKeys = true }

    internal fun clear(name: String) {
        store.enqueue(owner) { folder -> File(folder, name).delete() }
    }

    internal fun isActive() = active()

    internal fun <T> save(name: String, serializer: KSerializer<T>, value: T?) =
        store.enqueue(owner) { folder -> persist(File(folder, name), serializer, value) }

    private fun <T> persist(file: File, serializer: KSerializer<T>, value: T?): Boolean {
        if (!active()) return false

        return if (value == null) file.delete()
        else decoded { json.encodeToString(serializer, value) }?.let { write(file, it) } ?: false
    }

    /** Reconcile a lost save response in the same queued operation as the read, ahead of any new typing. */
    internal suspend fun <T : Any> load(name: String, serializer: KSerializer<T>, pending: (T) -> T? = { it }): T? {
        val result = store.enqueue(owner) { folder ->
            val file = File(folder, name)
            val text = read(file) ?: return@enqueue null
            val original = decoded { json.decodeFromString(serializer, text) } ?: return@enqueue null
            val remaining = pending(original)

            if (remaining != original) persist(file, serializer, remaining)

            remaining
        }

        return result.await()?.takeIf { active() }
    }
}
