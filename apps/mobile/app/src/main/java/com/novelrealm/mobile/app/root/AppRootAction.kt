package com.novelrealm.mobile.app.root

import com.novelrealm.mobile.core.data.shade.PushTarget

sealed interface AppRootAction {

    /** The user tapped a notification: its target waits for the session, if the user must sign in first. */
    data class OpenNotification(val target: PushTarget) : AppRootAction

    /** The navigation reached the target: the notification is marked read. */
    data class NotificationOpened(val target: PushTarget) : AppRootAction

    /** The colour of the member's banner at [url] was sampled, for the theme « À partir de la bannière ». */
    data class BannerSampled(val url: String, val seed: Int?) : AppRootAction
}
