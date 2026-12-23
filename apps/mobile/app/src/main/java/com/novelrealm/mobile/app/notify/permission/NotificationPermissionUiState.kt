package com.novelrealm.mobile.app.notify.permission

/** Whether the permission to notify is [due]: the screens of the account are open, and it has no answer yet. */
data class NotificationPermissionUiState(val due: Boolean = false)
