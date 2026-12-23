package com.novelrealm.mobile.core.data.library

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.categoryedit.CreateCategoryWithName
import com.novelrealm.mobile.core.data.categoryedit.DeleteCategory
import com.novelrealm.mobile.core.data.categoryedit.RenameCategory
import com.novelrealm.mobile.core.data.categoryedit.ReorderCategory
import com.novelrealm.mobile.core.data.categoryedit.ResetCategoryFlags
import com.novelrealm.mobile.core.data.categoryedit.SetSortModeForCategory
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapterlookup.GetChapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.listing.ChapterDownloads
import com.novelrealm.mobile.core.data.history.GetNextChapters
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.library.favorite.GetLibraryNovel
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.library.shelf.CategoryEdits
import com.novelrealm.mobile.core.data.library.shelf.LibraryComponent
import com.novelrealm.mobile.core.data.library.shelf.LibraryEdits
import com.novelrealm.mobile.core.data.library.shelf.LibraryReads
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novellookup.GetNovel
import com.novelrealm.mobile.core.data.source.ExtensionsFixture
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.BasePreferences
import com.novelrealm.mobile.core.preference.settings.SourcePreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/**
 * The library of the tests: Mihon's interactors over the database of [fixture], wired as the app wires them, with no
 * extension added, so that every source is unknown and named by its id. The computation runs on [dispatcher].
 */
class LibraryTestbed(
    val fixture: DatabaseFixture,
    folder: File,
    dispatcher: CoroutineDispatcher,
    scope: CoroutineScope,
) {

    val libraryPreferences = LibraryPreferences(InMemoryPreferenceStore())
    val basePreferences = BasePreferences(InMemoryPreferenceStore())

    val categoryRepository = CategoryRepository(fixture.handler)
    val novelCategoryRepository = NovelCategoryRepository(fixture.handler)
    val novelRepository = NovelRepository(fixture.handler)
    val chapterRepository = ChapterRepository(fixture.handler)

    /** The downloads over the same database, whose novels of the test site count their files. */
    val downloads = DownloadTestbed.over(fixture, scope, dispatcher)
    val listing = ChapterDownloads(downloads.manager, basePreferences.downloadedOnly.changes())

    /** The covers kept of the novels, under [folder]. */
    val coverCache = CoverCache { folder }

    private val sourcePreferences = SourcePreferences(InMemoryPreferenceStore(), deviceLanguage = "en")
    private val extensions = ExtensionsFixture(emptyList(), folder, dispatcher)
    private val getChapters = GetChaptersByNovelId(chapterRepository)
    private val getCategories = GetCategories(categoryRepository, novelCategoryRepository)

    val component = LibraryComponent(
        LibraryReads(GetLibraryNovel(LibraryRepository(fixture.handler)), getCategories,
            GetNextChapters(getChapters, GetNovel(novelRepository), HistoryRepository(fixture.handler),
                GetChapter(chapterRepository))) { listing },
        LibraryEdits(SetNovelCategories(novelCategoryRepository),
            UpdateNovel(novelRepository, FetchInterval(getChapters)), SetReadStatus(chapterRepository),
            SetSortModeForCategory(libraryPreferences, categoryRepository), coverCache),
        CategoryEdits(CreateCategoryWithName(categoryRepository, libraryPreferences),
            RenameCategory(categoryRepository), ReorderCategory(categoryRepository),
            DeleteCategory(categoryRepository),
            ResetCategoryFlags(libraryPreferences, categoryRepository)),
        extensions.registry(sourcePreferences.addedExtensions, scope),
        SourceRepository(fixture.handler),
        dispatcher,
    )

    /** The categories the member made, by name, the default one left out. */
    suspend fun categories(): Map<String, Category> =
        categoryRepository.getAll().filterNot { it.isSystemCategory }.associateBy { it.name }
}
