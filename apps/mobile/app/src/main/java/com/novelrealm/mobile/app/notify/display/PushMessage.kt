package com.novelrealm.mobile.app.notify.display

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.inbox.notificationDestination
import com.novelrealm.mobile.core.data.shade.PushTarget

/** Both live hints and recovery use the same permission-filtered row. */
data class PushMessage(val notice: SocialNoticeResponse, val target: PushTarget) {
    val seq: Long get() = notice.seq
}

internal fun pushMessageOf(row: SocialNoticeResponse, account: Long?): PushMessage =
    PushMessage(row, PushTarget.notice(row.id, account, chapter = notificationDestination(row)))
