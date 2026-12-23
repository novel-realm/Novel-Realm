package com.novelrealm.mobile.core.data.synccover

import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncapply.SyncResponseApplier
import com.novelrealm.mobile.core.data.syncrun.FakeSyncServer
import com.novelrealm.mobile.core.data.syncrun.SYNC_JSON
import com.novelrealm.mobile.core.data.syncrun.SyncDevice
import com.novelrealm.mobile.core.data.syncrun.SyncLoop
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.ProfilesFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val IMAGE = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 4, 2)
private val READER = ProfileKey.Account(4)
private val FRIEND = ProfileKey.Account(5)
private val ARRIVED = Instant.fromEpochMilliseconds(1_900_000_000_000)

private object ArrivalClock : Clock {
    override fun now(): Instant = ARRIVED
}

/** The images of the custom covers between the devices of a member (decision D12 B). */
class CoverTransferTest {

    private val io = UnconfinedTestDispatcher()

    @get:Rule
    val folder = TemporaryFolder()

    private val api = FakeCoverApi()

    @Test
    fun aCoverChosenOnOneDeviceIsDrawnOnTheOtherOnceItsImageArrives() = runTest {
        val phone = CustomCovers(CoverCache { folder.newFolder("phone") })
        val tablet = CustomCovers(CoverCache { folder.newFolder("tablet") })
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val sha256 = phone.store(IMAGE)

        NovelRepository(fixture.handler).update(NovelUpdate(novel.id) { customCover = sha256 })
        CoverTransfer(api, phone, fixture.handler, io).upload()
        CoverTransfer(api, tablet, fixture.handler, io, ArrivalClock).downloadMissing()

        assertEquals(emptyList<String>(), phone.pending())
        assertArrayEquals(IMAGE, checkNotNull(tablet.file(sha256)).readBytes())
        assertEquals(ARRIVED, NovelRepository(fixture.handler).getNovelById(novel.id).coverLastModified)
    }

    @Test
    fun aCoverChosenByAnAccountNeverGoesUpUnderTheNextOneOfThePhone() = runTest {
        val covers = CustomCovers(CoverCache { folder.newFolder("phone") })
        val phone = ProfilesFixture(folder.root)
        val transfer = CoverTransfer(api, covers, phone.handler, io)

        phone.profiles.open(READER)

        val novels = NovelRepository(phone.handler)
        val novel = novels.insertNetworkNovel(listOf(networkNovel(sourceId = SourceRepository(phone.handler)
            .ensureSource("site")))).single()
        val sha256 = covers.store(IMAGE)

        novels.update(NovelUpdate(novel.id) { customCover = sha256 })
        phone.profiles.open(FRIEND)

        assertTrue(transfer.upload())
        assertEquals(emptySet<String>(), api.stored.keys)
        assertEquals(listOf(sha256), covers.pending())

        phone.profiles.open(READER)
        transfer.upload()

        assertEquals(setOf(sha256), api.stored.keys)
        assertEquals(emptyList<String>(), covers.pending())
    }

    @Test
    fun aServerThatLostTheCoversReceivesThemAgainOnceTheLibraryWasPulled() = runTest {
        val covers = CustomCovers(CoverCache { folder.newFolder("phone") })
        val server = FakeSyncServer()
        val phone = SyncDevice.open(server)
        val transfer = CoverTransfer(api, covers, phone.fixture.handler, io)
        val applier = SyncResponseApplier(phone.fixture.handler, NovelWriteLocks(),
            onServerReset = { transfer.sendAgain() })
        val loop = SyncLoop(phone.fixture.handler, phone.fixture.profiles, server, applier, SYNC_JSON)
        val sha256 = covers.store(IMAGE)

        NovelRepository(phone.fixture.handler).update(NovelUpdate(phone.addNovel().id) { customCover = sha256 })
        loop.run()
        transfer.upload()

        assertEquals(emptyList<String>(), covers.pending())

        api.stored.clear()
        server.forgetBatches()
        loop.run()
        transfer.upload()

        assertEquals(setOf(sha256), api.stored.keys)
    }

    @Test
    fun anImageTheServerDoesNotHoldYetComesAtTheNextSync() = runTest {
        val tablet = CustomCovers(CoverCache { folder.newFolder("tablet") })
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val sha256 = CustomCovers.sha256Of(IMAGE)
        val transfer = CoverTransfer(api, tablet, fixture.handler, io, ArrivalClock)

        NovelRepository(fixture.handler).update(NovelUpdate(novel.id) { customCover = sha256 })
        transfer.downloadMissing()

        assertEquals(null, tablet.file(sha256))

        api.stored[sha256] = IMAGE
        transfer.downloadMissing()

        assertArrayEquals(IMAGE, checkNotNull(tablet.file(sha256)).readBytes())
    }
}
