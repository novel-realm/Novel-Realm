package com.novelrealm.mobile.core.data.download.manager

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.extension.noExtensions
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.SiteSources
import com.novelrealm.mobile.core.data.source.registry.SourceFactory
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.data.syncprofile.ProfileFiles
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val SITE = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = "chikari",
    name = "Chikari", language = "en", baseUrl = "https://chikari.moe", kotlin = "Chikari")

private val LISTED = ExtensionCatalog.EMPTY.copy(sites = listOf(SITE))

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32], application = ScreenshotApplication::class)
class DownloadsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun TestScope.downloads(fixture: DatabaseFixture): Downloads {
        val store = InMemoryPreferenceStore()
        val catalog = MutableStateFlow(ExtensionCatalog.EMPTY)
        val sites = SiteSources(catalog, MutableStateFlow(emptySet()),
            SourceFactory(OkHttpClient(), folder.root, backgroundScope), backgroundScope, { LISTED })
        val registry = SourceRegistry(sites, noExtensions(folder.root, backgroundScope), catalog, backgroundScope)
        val phone = ProfileDatabases(ProfileFiles(folder.root), { error("The phone has no other profile") },
            fixture.handler)
        val input = DownloadsInput(fixture.profiles, phone, DownloadPreferences(store), LibraryPreferences(store),
            BasePreferences(store)) { registry }

        return Downloads(ApplicationProvider.getApplicationContext<Context>(), input, backgroundScope,
            UnconfinedTestDispatcher(testScheduler))
    }

    /** [count] chapters the profile left in its stored queue, their site listed by its index then. */
    private suspend fun DatabaseFixture.queued(count: Int, favorite: Boolean = true): List<Chapter> {
        SourceRepository(handler).store(LISTED.rows())

        val chapters = chapters(novel(sourceId = HttpSource.generateId(SITE.key), favorite = favorite).id, count)

        handler.write { chapters.forEach { database.download_queueQueries.enqueue(it.id) } }

        return chapters
    }

    private fun Downloads.queuedIds() = manager.queueState.value.map { it.chapter.id }

    @Test
    fun theStoredQueueComesBackBeforeAnythingElseReadTheIndex() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = fixture.queued(2)
        val downloads = downloads(fixture)

        runCurrent()

        assertEquals(chapters.map { it.id }, downloads.queuedIds())
    }

    @Test
    fun aQueuedChapterTheSiteNoLongerListsLeavesTheQueue() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = fixture.queued(3)
        val downloads = downloads(fixture)

        runCurrent()
        ChapterListRepository(fixture.handler)
            .updateFromRemote(ChapterListChange(droppedIds = listOf(chapters[1].id)))
        runCurrent()

        assertEquals(listOf(chapters[0].id, chapters[2].id), downloads.queuedIds())
    }

    @Test
    fun clearingTheDatabaseTakesTheChaptersOfItsNovelsOutOfTheQueue() = runTest {
        val fixture = DatabaseFixture.open()

        fixture.queued(2, favorite = false)

        val downloads = downloads(fixture)

        runCurrent()
        assertEquals(2, downloads.queuedIds().size)

        LibraryRepository(fixture.handler)
            .deleteNonLibraryNovel(listOf(HttpSource.generateId(SITE.key)), keepRead = false)
        runCurrent()

        assertEquals(emptyList<Long>(), downloads.queuedIds())
    }
}
