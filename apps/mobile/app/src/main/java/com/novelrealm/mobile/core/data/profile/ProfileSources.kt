package com.novelrealm.mobile.core.data.profile

import com.novelrealm.mobile.core.data.account.MemberRepository
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.notification.NotificationRepository
import com.novelrealm.mobile.core.data.messages.MessageDirectoryRepository

class ProfileSources(
    val members: MemberRepository,
    val users: UserRepository,
    val directory: MessageDirectoryRepository? = null,
    val notifications: NotificationRepository? = null,
)
