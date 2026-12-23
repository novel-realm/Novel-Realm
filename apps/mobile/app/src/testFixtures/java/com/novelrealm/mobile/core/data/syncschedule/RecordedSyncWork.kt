package com.novelrealm.mobile.core.data.syncschedule

import com.novelrealm.mobile.core.database.profile.ProfileKey

/** The jobs the sync asks for, written down: a test runs the sync itself. */
class RecordedSyncWork : SyncWork {

    /** How many syncs were asked at once. */
    var syncs = 0
        private set

    /** The retries asked: the wait in milliseconds, and which try it is. */
    val retries = mutableListOf<Pair<Long, Int>>()

    override fun sync(profile: ProfileKey) {
        syncs++
    }

    override fun retry(profile: ProfileKey, delayMillis: Long, attempt: Int) {
        retries += delayMillis to attempt
    }

    override fun syncPeriodically(profile: ProfileKey) = Unit

    override fun uploadCovers(profile: ProfileKey) = Unit

    override suspend fun cancel(profile: ProfileKey) = Unit
}
