package com.novelrealm.mobile.app.notify.catchup

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.app.notify.display.PushMessage
import com.novelrealm.mobile.app.notify.display.pushMessageOf
import com.novelrealm.mobile.core.data.notification.CATCH_UP_PAGE_SIZE
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.notification.PostReplyAlert
import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.session.AccountKey
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.dataOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** A bound on one run, should the server keep answering full pages: the next run goes on from where this one ended. */
private const val MAX_PAGES = 10

/**
 * Shows the unread notifications the pushes did not bring: when Firebase dropped messages it held too long, and on a
 * phone without Google Play services, where no push comes at all. The server answers after a seq the oldest first, a
 * page at a time; the seq kept moves to each notification once shown, never further, so that a run cut short loses
 * nothing. A first run of the session shows nothing and starts from the newest notification: the bell holds the past.
 */
class NotificationCatchUp(
    private val notifications: NotificationRepository,
    private val store: PushStore,
    private val session: SessionStore,
    private val conversationOnScreen: () -> Long? = { null },
    private val show: suspend (PushMessage) -> Unit,
) {

    private val lock = Mutex()

    /** Capture existing history before a new device can receive hints. Share the worker's first snapshot. */
    suspend fun prepare() {
        if (store.highestSeq.value != null) return

        lock.withLock {
            if (session.isAuthenticated.value && store.highestSeq.value == null) startFromNow(session.account.value)
        }
    }

    /** Resume only after the last processed row. */
    suspend fun run(after: Long? = null): Boolean = lock.withLock {
        val account = session.account.value
        val cursor = store.highestSeq.value ?: after

        if (!session.isAuthenticated.value) return@withLock true

        val caughtUp = if (cursor == null) startFromNow(account) else showAfter(cursor, account)

        if (current(account)) notifications.refresh()

        caughtUp
    }

    // Signing back in as the same member starts a new inbox with its own cursor.
    private fun current(account: AccountKey?) = session.isAuthenticated.value && session.account.value === account

    private suspend fun startFromNow(account: AccountKey?): Boolean {
        val latest = notifications.newest(count = 1).dataOrNull()?.let { it.firstOrNull()?.seq ?: 0L }

        if (current(account)) latest?.let(store::startInbox)

        return latest != null
    }

    private suspend fun showAfter(start: Long, account: AccountKey?): Boolean {
        var cursor = start
        var pages = 0
        var page: List<SocialNoticeResponse>?

        do {
            page = notifications.unreadAfter(cursor).dataOrNull()
            page?.forEach { notification ->
                deliver(notification, account)

                if (!current(account)) return true

                store.recordSeq(notification.seq)
                cursor = maxOf(cursor, notification.seq)
            }

            pages += 1
        } while (page != null && page.size >= CATCH_UP_PAGE_SIZE && pages < MAX_PAGES)

        return page != null && page.size < CATCH_UP_PAGE_SIZE
    }

    /** What reaches the conversation on screen is read there, a reaction as a message: it rings nowhere. */
    private suspend fun deliver(notification: SocialNoticeResponse, account: AccountKey?) {
        if (notification.actorDeleted || !current(account)) return

        val post = notification.postId
        val reply = notification.replyId

        if (post != null && reply != null) notifications.postReplies.emit(PostReplyAlert(post, reply))

        if (!current(account)) return

        val message = pushMessageOf(notification, session.userId())
        val conversation = message.notice.conversationId

        if (conversation != null && conversation == conversationOnScreen())
            notifications.readTarget("CONVERSATION", conversation)
        else show(message)
    }
}
