package com.novelrealm.mobile.core.ui.noticequeue

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A removal the screen already hides by [key], waiting for its [notice] and its « Annuler » to end. Once [sent] it
 * stays hidden until the server answers, without its notice: « Annuler » would no longer hold anything back.
 */
data class PendingCommit<K>(val key: K, val notice: NrNotice, val sent: Boolean = false)

internal fun <K> List<PendingCommit<K>>.keys(): Set<K> = mapTo(mutableSetOf()) { it.key }

internal fun List<PendingCommit<*>>.notices(): List<NrNotice> = filterNot { it.sent }.map { it.notice }

/**
 * Removals shown at once and sent once their notice ends without « Annuler ». The snackbar ends it with its screen,
 * and what still waits when [scope] ends is sent then, so that leaving never takes a removal back. [changed] receives
 * what waits, in the order it was staged.
 */
class DeferredCommits<K>(private val scope: CoroutineScope, private val changed: (List<PendingCommit<K>>) -> Unit) {
    private class Entry<K>(var pending: PendingCommit<K>) {
        val resolved = CompletableDeferred<Unit>()
        var undone = false
    }

    private val entries = mutableListOf<Entry<K>>()

    /** Hides [key] under [message] until its notice ends; a key already waiting stays as it is, sent once. */
    fun stage(key: K, message: String, commit: suspend () -> Unit) = stage(key, UiText.Raw(message), commit = commit)

    /** As above, for a removal that already took [key] away, which [restore] gives back on « Annuler ». */
    fun stage(key: K, message: UiText, restore: () -> Unit = {}, commit: suspend () -> Unit) {
        if (entries.any { it.pending.key == key }) return

        val notice = NrNotice(UUID.randomUUID().toString(), message, UiText.Resource(R.string.common_undo),
            endsWithScreen = true)
        val entry = Entry(PendingCommit(key, notice))
        entries += entry
        publish()
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                entry.resolved.await()
            } finally {
                withContext(NonCancellable) {
                    if (entry.undone) restore() else commit()

                    if (entries.remove(entry)) publish()
                }
            }
        }
    }

    /** The notice [noticeId] ended, with « Annuler » when [undo]; false when no removal waits on that notice. */
    fun resolve(noticeId: String, undo: Boolean): Boolean {
        val entry = entries.firstOrNull { it.pending.notice.id == noticeId && !it.pending.sent } ?: return false

        // Closing the screen can cancel await even after the member has chosen to undo.
        entry.undone = undo

        if (undo) entries.remove(entry) else entry.pending = entry.pending.copy(sent = true)

        publish()
        entry.resolved.complete(Unit)

        return true
    }

    private fun publish() = changed(entries.map { it.pending })
}
