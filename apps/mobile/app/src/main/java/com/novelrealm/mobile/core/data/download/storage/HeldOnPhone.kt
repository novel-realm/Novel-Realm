package com.novelrealm.mobile.core.data.download.storage

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.download.manager.UnreadDownloads
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.profile.ProfileKey

/**
 * The downloads the accounts of this phone have still to read, each account asked in its own database: a novel holds
 * its files for those that have it in their library, and an account whose data were erased holds none.
 */
class UnreadOnPhone(private val databases: ProfileDatabases) : UnreadDownloads {

    // The account open is asked too: a deletion left pending by another one may run in its session
    override suspend fun of(sourceId: Long, novelUrl: String, chapterUrls: List<String>): Set<String> =
        databases.files.accounts().flatMapTo(HashSet()) { account ->
            databases.read(ProfileKey.Account(account)) { unread(sourceId, novelUrl, chapterUrls) }
        }
}

/** Those of [chapterUrls] this account has not read, the chapters its list does not hold yet included. */
private suspend fun Database.unread(sourceId: Long, novelUrl: String, chapterUrls: List<String>): List<String> {
    val novel = novelQueries.getNovelByUrlAndSource(sourceId, novelUrl).awaitAsOneOrNull()

    if (novel?.user_favorite_at == null) return emptyList()

    val read = chapterQueries.getAllChaptersByNovelId(novel.id).awaitAsList().filter { it.user_read }
        .mapTo(HashSet()) { it.remote_url }

    return chapterUrls.filterNot { it in read }
}
