package com.novelrealm.mobile.core.data.shade

import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.Context
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

/** Turns [group] off as the settings of Android do, through a method the apps do not see. */
fun Context.turnOff(group: ShadeChannelGroup) {
    val blocked = NotificationChannelGroup(group.id, getString(group.title))

    ReflectionHelpers.callInstanceMethod<Unit>(blocked, "setBlocked",
        ClassParameter.from(Boolean::class.javaPrimitiveType, true))
    getSystemService(NotificationManager::class.java).createNotificationChannelGroup(blocked)
}
