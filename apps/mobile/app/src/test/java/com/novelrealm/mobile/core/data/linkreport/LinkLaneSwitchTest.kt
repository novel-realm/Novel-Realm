package com.novelrealm.mobile.core.data.linkreport

import com.novelrealm.client.api.SheetApi
import com.novelrealm.client.model.SheetLookupRequest
import com.novelrealm.client.model.SheetLookupResponse
import com.novelrealm.client.model.SheetReportRequest
import com.novelrealm.client.model.SheetReportResponse
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncOptions
import com.novelrealm.mobile.core.data.chaptersync.SyncChaptersWithSource
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.link.LinkJobRepository
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.link.LinkSession
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.siteChapters
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.ProfilesFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.profile.ProfileClosedException
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlin.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val READER = ProfileKey.Account(4)
private val FRIEND = ProfileKey.Account(5)

private class SilentSheets : SheetApi {
    override suspend fun report(sheetReportRequest: SheetReportRequest): SheetReportResponse =
        error("The lane reports nothing once its profile closed")

    override suspend fun lookup(sheetLookupRequest: SheetLookupRequest): List<SheetLookupResponse> =
        error("The lane never looks a novel up")
}

/** The link lane of an account while the next one signs in: a novel's id names another novel in the other database. */
class LinkLaneSwitchTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val phone by lazy { ProfilesFixture(folder.root) }
    private val novels by lazy { NovelRepository(phone.handler) }
    private val chapters by lazy { ChapterRepository(phone.handler) }
    private val jobs by lazy { LinkJobRepository(phone.handler) }

    private fun lane(source: PagedSource): LinkLane {
        val locks = NovelWriteLocks()
        val sync = SyncChaptersWithSource(novels, ChapterListRepository(phone.handler),
            UpdateNovel(novels, FetchInterval(GetChaptersByNovelId(chapters))), locks,
            ChapterSyncOptions(LibraryPreferences(InMemoryPreferenceStore())) { _, _ -> emptySet() })

        return LinkLane(LinkLaneParts(jobs, novels, chapters, LinkRepository(phone.handler),
            { LaneSite("paged", "en", source) }, sync) { _, _ -> null }, SilentSheets(), locks)
    }

    private suspend fun novelOf(profile: ProfileKey, title: String): Long {
        phone.profiles.open(profile)

        val source = SourceRepository(phone.handler).ensureSource("paged")

        return novels.insertNetworkNovel(listOf(networkNovel(title, source))).single().id
    }

    @Test
    fun aSiteListedWhileTheNextAccountSignsInWritesNothingInItsDatabase() = runTest {
        val friends = novelOf(FRIEND, "The book of the friend")
        val readers = novelOf(READER, "The book of the reader")
        val source = PagedSource(listOf(siteChapters(1..120)))

        source.beforePage = { phone.profiles.open(FRIEND) }
        jobs.enqueue(readers, LinkReason.LIBRARY, Clock.System.now())

        val drained = async {
            LinkSession(phone.handler, MutableStateFlow(true)).during(READER.name) { lane(source).drain() }
        }

        drained.join()

        assertTrue(drained.getCompletionExceptionOrNull() is ProfileClosedException)
        assertEquals(readers, friends)
        assertEquals(0, chapters.getChaptersByNovelId(friends).size)
        assertEquals(null, jobs.nextAt())

        phone.profiles.open(READER)

        assertEquals(readers, jobs.dueJobs(Clock.System.now(), 5).single().novelId)
    }
}
