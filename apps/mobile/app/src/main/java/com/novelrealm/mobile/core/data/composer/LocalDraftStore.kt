package com.novelrealm.mobile.core.data.composer

import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.serialization.KSerializer

/** What [screen] last did with the draft in [file]: it wrote it or, once [cleared], sent or erased it. */
internal class DraftTouch(val file: File, val screen: Any, val cleared: Boolean)

internal class LocalDraftStore(
    private val scope: CoroutineScope,
    private val root: () -> File,
    private val account: () -> Long?,
) {
    private var last: Job? = null

    /** The last touch of each draft: another screen may still show it, or wait for the server to take it. */
    internal val touches = ConcurrentHashMap<File, DraftTouch>()
    internal val clears = MutableSharedFlow<DraftTouch>(extraBufferCapacity = CLEAR_BUFFER)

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

    private companion object {
        const val CLEAR_BUFFER = 16
    }
}

class DraftFolder internal constructor(
    internal val owner: Long,
    private val active: () -> Boolean,
    private val store: LocalDraftStore,
) {
    /** The drafts of [owner] as a screen sends or erases them. */
    internal val clears: Flow<DraftTouch> = store.clears.filter { it.file.parent == owner.toString() }

    internal fun clear(name: String, screen: Any = this) {
        val touch = DraftTouch(key(name), screen, cleared = true)
        store.touches[touch.file] = touch
        store.clears.tryEmit(touch)
        store.enqueue(owner) { folder -> File(folder, name).delete() }
    }

    internal fun isActive() = active()

    internal fun lastTouch(name: String): DraftTouch? = store.touches[key(name)]

    internal fun <T> save(name: String, serializer: KSerializer<T>, value: T?, screen: Any = this): Deferred<Boolean?> {
        // Accept the keystroke in its session. An account switch may happen before the queued write runs.
        if (!active()) return CompletableDeferred(false)

        store.touches[key(name)] = DraftTouch(key(name), screen, cleared = false)

        return store.enqueue(owner) { folder -> persist(File(folder, name), serializer, value) }
    }

    private fun key(name: String) = File(owner.toString(), name)

    private fun <T> persist(file: File, serializer: KSerializer<T>, value: T?): Boolean {
        return if (value == null) file.delete()
        else decoded { bookRefJson.encodeToString(serializer, value) }?.let { write(file, it) } ?: false
    }

    /** Reconcile a lost save response in the same queued operation as the read, ahead of any new typing. */
    internal suspend fun <T : Any> load(name: String, serializer: KSerializer<T>, pending: (T) -> T? = { it }): T? {
        val result = store.enqueue(owner) { folder ->
            val file = File(folder, name)
            val text = read(file) ?: return@enqueue null
            val original = decoded { bookRefJson.decodeFromString(serializer, text) } ?: return@enqueue null
            val remaining = pending(original)

            if (remaining != original && active()) persist(file, serializer, remaining)

            remaining
        }

        return result.await()?.takeIf { active() }
    }
}
