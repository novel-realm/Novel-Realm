package com.novelrealm.mobile.feature.settings.cleardatabase

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.sourcedb.GetSourcesWithNonLibraryNovel
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class ClearDatabaseViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun theSourcesWithNovelsOutsideTheLibraryAreListedWithTheirCount() = runTest {
        val fixture = DatabaseFixture.open()
        val sources = SourceRepository(fixture.handler)
        val alpha = sources.ensureSource("alpha")
        val beta = sources.ensureSource("beta")

        fixture.novel("Kept", alpha)
        fixture.novel("One", alpha, favorite = false)
        fixture.novel("Two", beta, favorite = false)
        fixture.novel("Three", beta, favorite = false)

        val model = ClearDatabaseViewModel(GetSourcesWithNonLibraryNovel(LibraryRepository(fixture.handler), sources))
        val state = model.uiState.first { !it.isLoading }

        assertEquals(listOf("alpha" to 1L, "beta" to 2L), state.items.map { it.source.key to it.count })
    }

    @Test
    fun aClearDeletesTheChosenSourceKeepingTheNovelsStartedWhenAsked() = runTest {
        val fixture = DatabaseFixture.open()
        val sources = SourceRepository(fixture.handler)
        val novels = NovelRepository(fixture.handler)
        val alpha = sources.ensureSource("alpha")
        val unread = fixture.novel("Unread", alpha, favorite = false)
        val started = fixture.novel("Started", alpha, favorite = false)
        val other = fixture.novel("Other", sources.ensureSource("beta"), favorite = false)

        ChapterRepository(fixture.handler).update(ChapterUpdate(fixture.chapters(started.id, 1).single().id) {
            read = true
        })

        fixture.driver.execute(null, "UPDATE chapter SET sync_dirty = 0", 0)

        val model = ClearDatabaseViewModel(GetSourcesWithNonLibraryNovel(LibraryRepository(fixture.handler), sources))

        val initial = model.uiState.first { !it.isLoading }

        assertEquals(1L, initial.items.single { it.id == alpha }.count)
        model.onAction(ClearDatabaseAction.SetKeepRead(false))
        model.uiState.first { it.items.single { row -> row.id == alpha }.count == 2L }
        model.onAction(ClearDatabaseAction.SetKeepRead(true))
        model.uiState.first { it.items.single { row -> row.id == alpha }.count == 1L }
        model.onAction(ClearDatabaseAction.Toggle(alpha))
        model.onAction(ClearDatabaseAction.ShowConfirmation)
        model.onAction(ClearDatabaseAction.Clear)

        val done = model.uiState.first { !it.clearing && it.selection.isEmpty() }

        assertEquals(false to emptySet<Long>(), done.confirming to done.selection)
        assertNull(novels.getNovelOrNull(unread.id))
        assertNotNull(novels.getNovelOrNull(started.id))
        assertNotNull(novels.getNovelOrNull(other.id))

        val notice = done.notices.single()

        assertEquals(UiText.Plural(R.plurals.clear_database_done_message, 1), notice.message)
        model.onAction(ClearDatabaseAction.NoticeShown(notice.id))
        assertEquals(emptyList<String>(), model.uiState.value.notices.map { it.id })
    }

    @Test
    fun aRowTheSyncHasYetToPushIsNeverDeleted() = runTest {
        val fixture = DatabaseFixture.open()
        val sources = SourceRepository(fixture.handler)
        val alpha = sources.ensureSource("alpha")
        val started = fixture.novel("Started", alpha, favorite = false)

        ChapterRepository(fixture.handler).update(ChapterUpdate(fixture.chapters(started.id, 1).single().id) {
            read = true
        })

        val model = ClearDatabaseViewModel(GetSourcesWithNonLibraryNovel(LibraryRepository(fixture.handler), sources))

        assertEquals(emptyList<Long>(), model.uiState.first { !it.isLoading }.items.map { it.id })
        model.onAction(ClearDatabaseAction.SetKeepRead(false))

        assertEquals(emptyList<Long>(), model.uiState.first { !it.isLoading }.items.map { it.id })
        assertEquals(0, LibraryRepository(fixture.handler).deleteNonLibraryNovel(listOf(alpha), keepRead = false))

        assertNotNull(NovelRepository(fixture.handler).getNovelOrNull(started.id))
    }
}
