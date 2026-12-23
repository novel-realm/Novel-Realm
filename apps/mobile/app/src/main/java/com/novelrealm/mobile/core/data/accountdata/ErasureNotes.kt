package com.novelrealm.mobile.core.data.accountdata

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

private const val FILE_NAME = "novelrealm_erasures"

/**
 * The accounts whose data this phone is to erase, on the disk before their session ends: once it ended, nothing else
 * names them, and an end of the app in between would leave their data behind. Each is a key of the file.
 */
class ErasureNotes internal constructor(private val storage: SharedPreferences) {

    constructor(context: Context) : this(context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE))

    fun accounts(): Set<Long> = storage.all.keys.mapNotNullTo(LinkedHashSet(), String::toLongOrNull)

    fun add(accountId: Long) = storage.edit(commit = true) { putBoolean(accountId.toString(), true) }

    fun remove(accountId: Long) = storage.edit(commit = true) { remove(accountId.toString()) }
}
