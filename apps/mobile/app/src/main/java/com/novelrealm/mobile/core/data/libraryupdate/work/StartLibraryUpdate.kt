package com.novelrealm.mobile.core.data.libraryupdate.work

/**
 * Starts Mihon's library update as the member asks it, from the pull to refresh or the menu of the library: of one
 * category, or of the whole library for null. False when an update already runs.
 */
class StartLibraryUpdate(private val start: suspend (categoryId: Long?) -> Boolean) {

    suspend fun await(categoryId: Long?): Boolean = start(categoryId)
}

class StartMetadataUpdate(private val start: suspend () -> Boolean) {
    suspend fun await(): Boolean = start()
}
