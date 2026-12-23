package com.novelrealm.mobile.app.notify.delivery

import com.novelrealm.mobile.core.data.live.BellChange
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.notification.PushStore

/** Asks for the work a change of the bell needs, which the live stream announces while the app is open. */
internal class BellWatch(
    private val notifications: NotificationRepository,
    private val store: PushStore,
    private val catchUp: () -> Unit,
    private val reconcile: () -> Unit,
) {
    private var asked = 0L

    /**
     * Only a line numbered past those shown needs the catch-up, once: it shows nothing of a line read elsewhere
     * before, which would otherwise stay past them. A read or a withdrawal changes what is there.
     */
    suspend fun changed(bell: BellChange?) {
        val known = store.highestSeq.value?.let { maxOf(it, asked) }

        if (bell == null || known == null || bell.seq > known) {
            asked = maxOf(asked, bell?.seq ?: 0)
            catchUp()
        } else if (notifications.heard(bell.unreadCount)) reconcile()
    }
}
