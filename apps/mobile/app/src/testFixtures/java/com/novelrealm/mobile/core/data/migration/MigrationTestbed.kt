package com.novelrealm.mobile.core.data.migration

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.extension.ListedExtensions
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.migration.migrate.MigrationNovels
import com.novelrealm.mobile.core.data.migration.migrate.MigrationParts
import com.novelrealm.mobile.core.data.migration.search.CandidateRepository
import com.novelrealm.mobile.core.data.migration.search.MigrationPickStore
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.novelsource.NovelSources
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.source.TestSite
import com.novelrealm.mobile.core.data.source.browse.BrowseRowsFixture
import com.novelrealm.mobile.core.data.source.browse.BrowsedSites
import com.novelrealm.mobile.core.data.source.globalsearch.GlobalSearchRepository
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import com.novelrealm.mobile.core.preference.store.plusAssign
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking

/** The sites of the migrations of the tests: three in English, and one in French, a language not enabled. */
val MIGRATION_SITES = listOf(TestSite("alpha", "Alpha"), TestSite("beta", "Beta"), TestSite("gamma", "Gamma"),
    TestSite("lumiere", "Lumière", "fr"))

/**
 * The migration of the tests, under [folder] on [dispatcher]: the extensions of [sites] answering as chikari.moe was
 * recorded, those of the repository of [phone], the preferences of Explorer, those of the migration among them, and a
 * database in memory the matches are stored in.
 */
class MigrationTestbed(folder: File, dispatcher: CoroutineDispatcher, scope: CoroutineScope,
    private val sites: List<TestSite> = MIGRATION_SITES) {

    val preferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
    val picks = MigrationPickStore()
    val extensions = ExtensionsFixture(sites, folder, dispatcher)
    val phone = ListedExtensions("alpha Alpha en 1.0.0").phone(folder, scope, dispatcher)
    val registry = extensions.registry(preferences.addedExtensions, scope, installed = phone.sources)

    // The database of the tests opens on the caller's thread, with nothing to wait for.
    val rows = runBlocking { BrowseRowsFixture(DatabaseFixture.open(), File(folder, "covers")) }

    private val novelSites = NovelSources(rows.sources, registry)
    private val candidateRows = rows.candidates(novelSites::of)

    val candidates = CandidateRepository(BrowsedSites(registry, extensions.index, preferences),
        GlobalSearchRepository(registry, preferences, rows.browsed, dispatcher), candidateRows, dispatcher)

    /** The migrations of the app on those sites; the link lane is left out. */
    val migrations = with(rows.fixture.handler) {
        val chapters = ChapterRepository(this)
        val novelCategories = NovelCategoryRepository(this)
        val byNovel = GetChaptersByNovelId(chapters)
        val parts = MigrationParts(novelSites::of, { rows.updateNovelFromRemote(it) }, byNovel, UpdateChapter(chapters),
            GetCategories(CategoryRepository(this), novelCategories),
            SetNovelCategories(novelCategories), UpdateNovel(rows.novels, FetchInterval(byNovel)),
            requestLink = { _, _ -> })

        MigrationNovels(parts, GetNovel(rows.novels), candidateRows.getChapterSummary,
            preferences.migrationFlags::get)
    }

    /**
     * Reads the index, stores its sites and adds the extensions of [added]; the sources are built once the scheduler
     * runs.
     */
    suspend fun start(added: List<String> = sites.map { it.key }) {
        rows.sources.store(extensions.index.current().rows())
        added.forEach { preferences.addedExtensions += it }
    }

    suspend fun sourceId(name: String): Long = registry.getCatalogueSources().first { it.name == name }.id
}
