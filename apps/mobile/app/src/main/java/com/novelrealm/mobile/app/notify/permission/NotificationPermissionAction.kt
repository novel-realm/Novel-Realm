package com.novelrealm.mobile.app.notify.permission

sealed interface NotificationPermissionAction {

    /** Android gave the answer of the user: the request is not made again in this session. */
    data object Answered : NotificationPermissionAction
}
