package com.novelrealm.mobile.feature.forge.keep

import com.novelrealm.mobile.core.data.card.store.cards.CardDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class DraftKeeper(private val scope: CoroutineScope, private val write: suspend (CardDraft) -> Boolean) {
    private val writing = Mutex()
    private var pending: CardDraft? = null
    private var writer: Job? = null

    fun changed(draft: CardDraft) {
        pending = draft

        if (writer?.isActive != true) writer = scope.launch { flush() }
    }

    suspend fun flush(): Boolean = writing.withLock {
        while (pending != null) {
            val draft = pending ?: break
            val stored = write(draft)

            if (pending == draft) {
                if (!stored) return@withLock false

                pending = null
            }
        }

        true
    }

    /** The process can die while rendering. Keep the edit on disk until the saved card replaces it. */
    suspend fun <T> replacing(save: suspend () -> T, done: (T) -> Boolean): T =
        writing.withLock {
            val waiting = pending
            val stored = waiting == null || write(waiting)
            val result = save()

            if (pending == waiting && (stored || done(result))) pending = null

            result
        }
}
