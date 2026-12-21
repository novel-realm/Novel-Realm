package com.novelrealm.module.notification.push;

/** What became of a message handed to FCM. */
enum PushStatus {
    /** FCM accepted it; it reaches the device when the device is reachable. */
    SENT,
    /** FCM no longer knows the token: the app was uninstalled, or its data cleared. The device is forgotten. */
    TOKEN_GONE,
    /** FCM refused it or did not answer; the bell still holds the notification. */
    FAILED,
    TRANSIENT,
    THROTTLED,
    /** The server sends no push: it has no FCM credentials, as in development. */
    DISABLED,
}
