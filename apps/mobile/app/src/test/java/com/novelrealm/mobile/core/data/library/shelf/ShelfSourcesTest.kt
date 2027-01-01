package com.novelrealm.mobile.core.data.library.shelf

import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.SourceRow
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.novel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val ALPHA = "lnreader:alpha"

@OptIn(ExperimentalCoroutinesApi::class)
class ShelfSourcesTest {

    @Test
    fun anOpenLibraryNamesASourceAsSoonAsItsRepositoryDoesAndNeverForAChangeOfTheLibrary() = runTest {
        val fixture = DatabaseFixture.open()
        val sources = SourceRepository(fixture.handler)
        val id = sources.ensureSource(ALPHA)
        val seen = mutableListOf<ShelfSource?>()

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            ShelfSources(sources).subscribe().collect { seen += it[id] }
        }

        sources.subscribeAll().first()
        fixture.novel(sourceId = id)
        sources.store(listOf(SourceRow(ALPHA, ALPHA, "Alpha", "all")))
        sources.subscribeAll().first { all -> all.any { it.installed } }

        assertEquals(id, HttpSource.generateId(ALPHA))
        assertEquals(listOf(ShelfSource(ALPHA, ""), ShelfSource("Alpha", "all")), seen)
    }
}
