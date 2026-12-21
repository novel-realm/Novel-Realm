package com.novelrealm.mobile.app.notify.delivery

import com.novelrealm.mobile.core.data.notification.PushStore
import com.novelrealm.mobile.core.data.session.SessionStore

/** A delayed or reordered FCM event wakes the ordered inbox reader. Only that reader advances its cursor. */
class PushHandler(
    private val session: SessionStore,
    private val store: PushStore,
    private val onChange: () -> Unit,
    private val catchUp: (Long) -> Unit,
) {
    fun onMessage(data: Map<String, String>) {
        val account = session.userId()

        if (account == null || !session.isAuthenticated.value || data["recipientId"]?.toLongOrNull() != account) return

        if (data["sync"] == "notification-read") {
            onChange()
        } else if (data["payloadType"] == "INBOX" || data["notificationId"]?.toLongOrNull() != null) {
            val seq = data["seq"]?.toLongOrNull()?.takeIf { it > 0 } ?: return

            // Without a baseline the first hint may be the last one sent. Recover eligible unread rows in order.
            store.startInbox(0)

            if (seq > (store.highestSeq.value ?: 0L)) catchUp(seq)
        }
    }
}
