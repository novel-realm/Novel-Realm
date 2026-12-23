package com.novelrealm.mobile.core.database.profile

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.database.Database
import java.io.File
import java.util.UUID

/**
 * The id of this device in a profile, which the server keeps the last batch of. It lives in the database and in a copy
 * in [mirrorFolder], a folder no backup holds: a database restored by any means then meets no copy, or another one,
 * and takes a new id, dropping the batch it was sending, so that two devices never push under one id.
 */
class DeviceIdentity(private val mirrorFolder: File) {

    suspend fun ensure(database: Database, profile: ProfileKey): String {
        val meta = database.metaQueries
        val stored = meta.getValue(MetaKeys.DEVICE_ID).awaitAsOneOrNull()
        val mirror = mirrorOf(profile)
        val mirrored = mirror.takeIf(File::exists)?.readText()?.trim()

        if (stored != null && stored == mirrored) return stored

        val fresh = UUID.randomUUID().toString()

        database.transaction {
            meta.setValue(MetaKeys.DEVICE_ID, fresh)
            meta.removeValue(MetaKeys.INFLIGHT_BATCH)
        }

        mirrorFolder.mkdirs()
        mirror.writeText(fresh)

        return fresh
    }

    /** Forgets the id of [profile], whose database is gone. */
    fun forget(profile: ProfileKey) {
        mirrorOf(profile).delete()
    }

    private fun mirrorOf(profile: ProfileKey) = File(mirrorFolder, "${profile.name}.device")
}
