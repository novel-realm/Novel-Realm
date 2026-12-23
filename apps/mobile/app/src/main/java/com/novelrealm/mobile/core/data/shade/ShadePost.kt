package com.novelrealm.mobile.core.data.shade

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Posts [notification], unless the member refused the notifications; says whether it did. */
internal fun NotificationManagerCompat.post(
    context: Context,
    id: Int,
    notification: Notification,
    tag: String? = null,
): Boolean {
    val refused = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED

    if (!refused) notify(tag, id, notification)

    return !refused
}

/** Cuts a title to [length] characters, for the line of a notification to hold it. */
internal fun String.chop(length: Int): String = if (this.length <= length) this else take(length - 1) + "…"
