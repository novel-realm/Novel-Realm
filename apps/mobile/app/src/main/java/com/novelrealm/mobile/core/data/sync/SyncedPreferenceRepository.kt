package com.novelrealm.mobile.core.data.sync

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.database.profile.DatabaseHandler

/** The settings that follow the account, each one stamped and sent to the sync when the member changes it. */
class SyncedPreferenceRepository(private val handler: DatabaseHandler) {

    suspend fun get(key: String): String? = handler.await {
        synced_preferenceQueries.getPreference(key).awaitAsOneOrNull()?.value_
    }

    suspend fun getAll(): Map<String, String> = handler.await {
        synced_preferenceQueries.getPreferences().awaitAsList().associate { it.key to it.value_ }
    }

    suspend fun set(key: String, value: String) = setAll(mapOf(key to value))

    suspend fun setAll(values: Map<String, String>) = handler.write {
        values.forEach { (key, value) -> database.synced_preferenceQueries.set(key, value, stamp) }
    }
}
