package com.novelrealm.mobile.app.notify.catchup

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.app.notify.display.PostedAlert
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.network.dataOrNull

private const val IDS_PER_REQUEST = 100

/** The largest page of the server; Android keeps no more notifications than that for one application. */
private const val SHADE_SIZE = 50

/** Reconciles a snapshot of posted IDs, so a notification arriving during a request stays in the shade. */
class NotificationShade(
    private val notifications: NotificationRepository,
    private val posted: () -> List<PostedAlert>,
    private val dismiss: (Set<String>) -> Unit,
    private val renew: (SocialNoticeResponse) -> Unit = {},
    internal val reconcileDirect: suspend () -> Boolean = { true },
) {
    suspend fun reconcile(): Boolean {
        val direct = reconcileDirect()

        return reconcileBell() && direct
    }

    private suspend fun reconcileBell(): Boolean {
        val read = mutableSetOf<String>()
        val alerts = posted()

        for (ids in alerts.map { it.id }.chunked(IDS_PER_REQUEST)) {
            val unread = notifications.activeAlerts(ids).dataOrNull() ?: return false
            read.addAll(ids - unread.toSet())
        }

        dismiss(read)

        val visible = alerts.filter { it.id !in read && (it.people > 0 || it.publication) }

        return visible.isEmpty() || reconcileContent(visible)
    }

    private suspend fun reconcileContent(visible: List<PostedAlert>): Boolean {
        val unread = notifications.newest(SHADE_SIZE, unreadOnly = true).dataOrNull() ?: return false
        val lines = unread.associateBy { it.id }
        var complete = true

        for (alert in visible) {
            val row = lines[alert.id]

            if (row == null) {
                if (alert.publication && !refreshOlder(alert.id)) complete = false
            } else if (alert.publication || row.actorId != alert.actorId || row.eventCount != alert.people) {
                renew(row)
            }
        }

        return complete
    }

    /** Muted Android channels can push an older, still visible excerpt off the first page of the inbox. */
    private suspend fun refreshOlder(id: String): Boolean {
        val row = notifications.target(id).dataOrNull() ?: return false

        if (row.read) dismiss(setOf(id)) else renew(row)

        return true
    }
}
