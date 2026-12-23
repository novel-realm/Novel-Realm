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

        return reconcilePeople(alerts.filter { it.people > 0 && it.id !in read })
    }

    /** A reaction taken back or a blocked member leaves the line of the others, which must not keep their name. */
    private suspend fun reconcilePeople(shared: List<PostedAlert>): Boolean {
        if (shared.isEmpty()) return true

        val lines = notifications.newest(SHADE_SIZE, unreadOnly = true).dataOrNull()?.associateBy { it.id }

        shared.forEach { alert ->
            lines?.get(alert.id)?.takeIf { it.actorId != alert.actorId || it.eventCount != alert.people }?.let(renew)
        }

        return lines != null
    }
}
