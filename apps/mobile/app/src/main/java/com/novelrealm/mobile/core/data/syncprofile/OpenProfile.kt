package com.novelrealm.mobile.core.data.syncprofile

import com.novelrealm.mobile.core.database.profile.ProfileKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take

/** The profile the screens show, from [opened], the profiles whose database opens one after the other. */
class OpenProfile(opened: Flow<ProfileKey>) {

    /**
     * Whether the screens that listen from now on belong to an account and stay: a sign-in opens another profile, after
     * which the activity starts again and takes with it any window of Android it asked for.
     */
    val isSettledAccount: Flow<Boolean> = opened.take(1).map { it is ProfileKey.Account }
}
