package com.novelrealm.mobile.core.data.syncrun

import app.cash.sqldelight.db.QueryResult
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.messages.MessageUuidSerializer
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.sync.MergedCategory
import com.novelrealm.mobile.core.data.syncapply.SyncResponseApplier
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import java.util.UUID
import kotlin.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule

/** The JSON of the app's network, as the in-flight batch is stored with it. */
val SYNC_JSON = Json {
    ignoreUnknownKeys = true
    serializersModule = SerializersModule { contextual(UUID::class, MessageUuidSerializer) }
}

/** The site every novel of the sync tests comes from. */
const val SITE = "site"

/** A device of the account: its own profile database, syncing with [server]. */
class SyncDevice private constructor(val fixture: DatabaseFixture, val server: FakeSyncServer, val sourceId: Long) {

    val mergedCategories = mutableListOf<MergedCategory>()

    val loop = SyncLoop(fixture.handler, fixture.profiles, server,
        SyncResponseApplier(fixture.handler, NovelWriteLocks(), onCategoryMerged = { mergedCategories += it }),
        SYNC_JSON) { server.now() }

    val deviceId: String get() = checkNotNull(fixture.profiles.session.value).deviceId

    suspend fun sync(): SyncOutcome = loop.run()

    /** A novel of [SITE] in the library, with [chapters] chapters. */
    suspend fun addNovel(title: String = "River", chapters: Int = 3): Novel {
        val novel = fixture.novel(title, sourceId)

        fixture.chapters(novel.id, chapters)

        return novelRow(title)
    }

    suspend fun novelRow(title: String = "River"): Novel =
        checkNotNull(NovelRepository(fixture.handler).getNovelByUrlAndSourceId("/novel/${title.lowercase()}", sourceId))

    suspend fun chapterRows(title: String = "River"): List<Chapter> =
        ChapterRepository(fixture.handler).getChaptersByNovelId(novelRow(title).id).sortedBy(Chapter::url)

    suspend fun markRead(chapterId: Long) =
        ChapterRepository(fixture.handler).update(ChapterUpdate(chapterId) { read = true })

    suspend fun finish(chapterId: Long, at: Instant) =
        ChapterRepository(fixture.handler).update(ChapterUpdate(chapterId) {
            read = true
            finishedAt = at
        })

    /** Runs [sql] on the profile, to set a stamp the clock would never give. */
    fun execute(sql: String) {
        fixture.driver.execute(null, sql, 0)
    }

    /** The first column of the first row of [sql], as a number. */
    fun number(sql: String): Long? = fixture.driver.executeQuery(null, sql, { cursor ->
        QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null)
    }, 0).value

    /** The first column of the first row of [sql], as text. */
    fun text(sql: String): String? = fixture.driver.executeQuery(null, sql, { cursor ->
        QueryResult.Value(if (cursor.next().value) cursor.getString(0) else null)
    }, 0).value

    fun pending(): Long = checkNotNull(number("SELECT " + PENDING_SQL))

    companion object {
        private const val PENDING_SQL = "(SELECT count(*) FROM novel WHERE sync_dirty = 1) + " +
            "(SELECT count(*) FROM chapter WHERE sync_dirty = 1) + " +
            "(SELECT count(*) FROM chapter_position WHERE sync_dirty = 1) + " +
            "(SELECT count(*) FROM history WHERE sync_dirty = 1)"

        suspend fun open(server: FakeSyncServer): SyncDevice {
            val fixture = DatabaseFixture.open()
            val source = SourceRepository(fixture.handler).ensureSource(SITE)

            return SyncDevice(fixture, server, source)
        }
    }
}
