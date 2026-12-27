package com.novelrealm.mobile.core.data.download.storage

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.download.manager.HeldDownloads
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.profile.ProfileKey

/**
 * The downloads the accounts of this phone still hold, each account asked in its own database: a novel holds its files
 * for those that have it in their library, and an account whose data were erased holds none.
 */
class HeldOnPhone(private val databases: ProfileDatabases) : HeldDownloads {

    // The account open is asked too: a deletion left pending by another one may run in its session
    override suspend fun of(sourceId: Long, novelUrl: String, chapterUrls: List<String>): Set<String> =
        databases.files.accounts().map(ProfileKey::Account).flatMapTo(HashSet()) { account ->
            // The settings of the account open, which the deletion follows, say what becomes of its own bookmarks
            val bookmarks = databases.handler.sessions.value?.key != account

            databases.read(account) { held(sourceId, novelUrl, chapterUrls, bookmarks) }
        }
}

/**
 * Those of [chapterUrls] this account has not read, the chapters its list does not hold yet included, and those it has
 * bookmarked when its [bookmarks] count.
 */
private suspend fun Database.held(sourceId: Long, novelUrl: String, chapterUrls: List<String>, bookmarks: Boolean):
    List<String> {
    val novel = novelQueries.getNovelByUrlAndSource(sourceId, novelUrl).awaitAsOneOrNull()

    if (novel?.user_favorite_at == null) return emptyList()

    val free = chapterQueries.getAllChaptersByNovelId(novel.id).awaitAsList()
        .filter { it.user_read && !(bookmarks && it.user_bookmark) }.mapTo(HashSet()) { it.remote_url }

    return chapterUrls.filterNot { it in free }
}
