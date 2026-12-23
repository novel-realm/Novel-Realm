// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, data/src/main/java/tachiyomi/data/manga/MangaRepositoryImpl.kt (the novel
// half; the library half is LibraryRepository).
// Modified for Novel Realm: manga renamed novel; no scanlators and no reader flags; the queries run through the
// profile's DatabaseHandler; update is the write funnel of the member's columns, which stamps each group set and marks
// the row for the sync; failures propagate rather than being logged and turned into false.
package com.novelrealm.mobile.core.data.novel

import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.write.WriteScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class NovelRepository(private val handler: DatabaseHandler) {

    suspend fun getNovelById(id: Long): Novel = handler.await {
        novelQueries.getNovelById(id).awaitAsOne().toNovel()
    }

    suspend fun getNovelOrNull(id: Long): Novel? = handler.await {
        novelQueries.getNovelById(id).awaitAsOneOrNull()?.toNovel()
    }

    fun subscribeNovel(id: Long): Flow<Novel> =
        handler.subscribeToOne { novelQueries.getNovelById(id) }.map { it.toNovel() }.distinctUntilChanged()

    suspend fun getNovelByUrlAndSourceId(url: String, sourceId: Long): Novel? = handler.await {
        novelQueries.getNovelByUrlAndSource(sourceId, url).awaitAsOneOrNull()?.toNovel()
    }

    fun subscribeNovelByUrlAndSourceId(url: String, sourceId: Long): Flow<Novel?> =
        handler.subscribeToOneOrNull { novelQueries.getNovelByUrlAndSource(sourceId, url) }
            .map { it?.toNovel() }
            .distinctUntilChanged()

    /** Whether a novel of the profile names the custom cover [hash]. */
    suspend fun isCustomCoverNamed(hash: String): Boolean = handler.await {
        novelQueries.countCustomCover(hash).awaitAsOne() > 0
    }

    /**
     * Inserts the novels a site listed, or refreshes those already stored, as one transaction: a library novel keeps
     * its details, which only the novel's own refresh changes, and learns the language variant that listed it.
     */
    suspend fun insertNetworkNovel(novels: List<Novel>): List<Novel> = handler.write {
        novels.map { novel -> upsertNetworkNovel(novel) }
    }

    suspend fun update(update: NovelUpdate) = updateAll(listOf(update))

    suspend fun updateAll(updates: List<NovelUpdate>) = handler.write {
        updates.forEach { update ->
            if (update.setsMemberState) updateMemberState(update)

            if (update.setsDeviceState) updateDeviceState(update)
        }
    }

    suspend fun updateRemote(update: NovelRemoteUpdate) = handler.write {
        database.novelQueries.updateRemote(
            remoteTitle = update.title,
            remoteAuthor = update.author,
            remoteArtist = update.artist,
            remoteDescription = update.description,
            remoteGenre = update.genre,
            remoteAltTitles = update.altTitles,
            remoteStatus = update.status,
            remoteCover = update.thumbnailUrl,
            remoteUpdateStrategy = update.updateStrategy,
            remoteMemo = update.memo,
            stateCoverLastModified = update.coverLastModified,
            stateInitialized = update.initialized,
            id = update.id,
        )
    }
}

private suspend fun WriteScope.upsertNetworkNovel(novel: Novel): Novel =
    database.novelQueries.insertNetworkNovel(
        sourceId = novel.source,
        remoteUrl = novel.url,
        remoteTitle = novel.title,
        remoteAuthor = novel.author,
        remoteArtist = novel.artist,
        remoteDescription = novel.description,
        remoteGenre = novel.genre,
        remoteAltTitles = novel.altTitles,
        remoteStatus = novel.status,
        remoteCover = novel.thumbnailUrl,
        remoteUpdateStrategy = novel.updateStrategy,
        remoteMemo = novel.memo,
        userChapterFlags = novel.chapterFlags,
        stateInitialized = novel.initialized,
        remoteVariantId = novel.variant,
        updateTitle = novel.title.isNotBlank(),
        updateCover = !novel.thumbnailUrl.isNullOrBlank(),
        updateDetails = novel.initialized,
    ).awaitAsOne().toNovel()

private suspend fun WriteScope.updateMemberState(update: NovelUpdate) {
    database.novelQueries.update(
        favoriteSet = update.isSet(update::favoriteAt),
        userFavoriteAt = update.favoriteAt,
        stamp = stamp,
        notesSet = update.isSet(update::notes),
        userNotes = update.notes.orEmpty(),
        chapterFlagsSet = update.isSet(update::chapterFlags),
        userChapterFlags = update.chapterFlags ?: 0,
        movedSet = update.isSet(update::movedTo),
        userMovedToSource = update.movedTo?.source,
        userMovedToUrl = update.movedTo?.url,
        coverSet = update.isSet(update::customCover),
        userCover = update.customCover,
        memberSet = true,
        id = update.id,
    )
}

private suspend fun WriteScope.updateDeviceState(update: NovelUpdate) {
    database.novelQueries.updateState(
        stateChapterLastUpdate = update.lastUpdate,
        stateChapterNextUpdate = update.nextUpdate,
        stateChapterFetchInterval = update.fetchInterval?.toLong(),
        stateCoverLastModified = update.coverLastModified,
        stateChapterListCompleteAt = update.chapterListCompleteAt,
        stateLastOpenedAt = update.lastOpenedAt,
        id = update.id,
    )
}
