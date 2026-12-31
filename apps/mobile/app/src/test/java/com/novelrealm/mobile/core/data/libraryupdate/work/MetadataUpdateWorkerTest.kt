package com.novelrealm.mobile.core.data.libraryupdate.work

import com.novelrealm.mobile.core.data.libraryupdate.LibraryUpdateTestbed
import com.novelrealm.mobile.core.data.libraryupdate.entry
import com.novelrealm.mobile.core.data.libraryupdate.libraryNovel
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateError
import com.novelrealm.mobile.core.data.libraryupdate.run.UpdateProgress
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MetadataUpdateWorkerTest {

    @Test
    fun theDetailsOfEveryNovelAreAskedAndNeverItsChapters() = runTest {
        val library = listOf(entry(libraryNovel(1)), entry(libraryNovel(2, source = 2)), entry(libraryNovel(3, 2)))
        val bed = LibraryUpdateTestbed(library)
        val warned = mutableListOf<Collection<Int>>()
        var finished = 0

        MetadataUpdateParts({ library }, bed.runner, UpdateProgress { _, _, _ -> }, { warned += it },
            { error("The refresh never asks for the foreground") }) { finished++ }.refresh()

        assertEquals(setOf(1L, 2L, 3L), bed.asked.map { it.novel.id }.toSet())
        assertTrue(bed.asked.all { it.fetchDetails && !it.fetchChapters && it.manualFetch })
        assertEquals(listOf(1, 2), warned.single().sorted())
        assertEquals(1, finished)
    }

    @Test
    fun aSiteThatFailsIsReportedAndTheOthersStillRefreshed() = runTest {
        val library = listOf(entry(libraryNovel(1)), entry(libraryNovel(2, source = 2)))
        val bed = LibraryUpdateTestbed(library).apply { failing = setOf(1L) }

        val report = MetadataUpdateParts({ library }, bed.runner, UpdateProgress { _, _, _ -> }, {},
            { error("The refresh never asks for the foreground") }) {}.refresh()

        assertEquals(listOf(2L), bed.asked.map { it.novel.id })
        assertEquals(UpdateError.NoChapters, report.failures.single().error)
    }
}
