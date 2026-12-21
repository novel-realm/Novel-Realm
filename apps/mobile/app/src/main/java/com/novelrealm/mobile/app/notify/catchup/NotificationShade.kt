package com.novelrealm.mobile.app.notify.catchup

import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.network.dataOrNull

private const val IDS_PER_REQUEST = 100

/** Reconciles a snapshot of posted IDs, so a notification arriving during a request stays in the shade. */
class NotificationShade(
    private val notifications: NotificationRepository,
    private val posted: () -> List<String>,
    private val dismiss: (Set<String>) -> Unit,
    internal val reconcileDirect: suspend () -> Boolean = { true },
) {
    suspend fun reconcile(): Boolean {
        val direct = reconcileDirect()

        return reconcileBell() && direct
    }

    private suspend fun reconcileBell(): Boolean {
        val read = mutableSetOf<String>()

        for (ids in posted().chunked(IDS_PER_REQUEST)) {
            val unread = notifications.activeAlerts(ids).dataOrNull() ?: return false
            read.addAll(ids - unread.toSet())
        }

        dismiss(read)

        return true
    }
}
