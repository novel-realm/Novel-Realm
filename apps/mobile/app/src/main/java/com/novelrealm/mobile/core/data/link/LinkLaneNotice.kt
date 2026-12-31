package com.novelrealm.mobile.core.data.link

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.ForegroundInfo
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.language.LocalizedContext
import com.novelrealm.mobile.core.data.shade.ShadeChannel
import com.novelrealm.mobile.core.data.shade.createShadeChannels

private const val NOTICE_ID = -401

/**
 * What an expedited run of the link lane shows while Android runs it as a foreground service, before Android 12, as
 * Mihon's workers give their foreground notification: silent, on a channel of low importance named in the app's
 * language, which this call creates or names again.
 */
fun linkLaneForeground(context: Context): ForegroundInfo {
    val localized = LocalizedContext(context)

    createShadeChannels(context, listOf(ShadeChannel.LINK_LANE))

    val notification = NotificationCompat.Builder(context, ShadeChannel.LINK_LANE.id)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(localized.getString(R.string.notification_link_lane_message))
        .setOngoing(true)
        .setSilent(true)
        .setOnlyAlertOnce(true)
        .build()

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ForegroundInfo(NOTICE_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
        ForegroundInfo(NOTICE_ID, notification)
    }
}
