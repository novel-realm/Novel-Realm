package com.novelrealm.mobile.core.data.syncrun

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.sync.MergedCategory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Two devices made a category of the same name apart: the settings of the one that loses its own are told. */
class SyncAnswersTest {

    @Test
    fun theDeviceWhoseCategoryTheServerAbsorbedLearnsWhichOneItBecame() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val tablet = SyncDevice.open(server)
        val kept = tablet.category("Adventure")
        val absorbed = phone.category("adventure")

        tablet.sync()
        phone.sync()

        assertEquals(listOf(MergedCategory(absorbed, kept)), phone.mergedCategories.distinct())
        assertEquals(emptyList<MergedCategory>(), tablet.mergedCategories)
    }

    @Test
    fun aCategoryMadeSignedOutJoinsTheOneOfTheAccountAndSaysSo() = runTest {
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val tablet = SyncDevice.open(server)
        val kept = tablet.category("Adventure")
        val local = phone.category("adventure")

        tablet.sync()
        phone.fixture.handler.write { database.metaQueries.setValue(PULL_FIRST, PULL_AFTER_MERGE) }
        phone.sync()

        assertEquals(listOf(MergedCategory(local, kept)), phone.mergedCategories.distinct())
    }

    @Test
    fun aClearOfTheHistoryTheServerRefusesStaysToSendAndGoesOnceItIsTaken() = runTest {
        val server = FakeSyncServer().apply { refusedSources += SITE }
        val phone = SyncDevice.open(server)

        HistoryRepository(phone.fixture.handler).resetHistoryByNovelId(phone.addNovel().id)
        phone.sync()
        phone.sync()

        val sent = server.requests.count { it.historyClears.isNotEmpty() }
        val refused = phone.number("SELECT count(*) FROM sync_rejection WHERE entity = 'history_clear'")

        server.refusedSources.clear()
        phone.execute("DELETE FROM sync_rejection")
        phone.sync()

        assertEquals(1, sent)
        assertEquals(1L, refused)
        assertEquals(setOf("$SITE|/novel/river"), server.clears.keys)
        assertEquals(0L, phone.number("SELECT count(*) FROM history_clear WHERE sync_dirty = 1"))
    }

    private suspend fun SyncDevice.category(name: String): String {
        val categories = CategoryRepository(fixture.handler)

        categories.insert(NewCategory(name, 0))

        return categories.getAll().single { it.name == name }.uuid
    }
}
