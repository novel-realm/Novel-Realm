package com.novelrealm.mobile.core.data.synccover

import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.database.ProfilesFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.profile.ProfileKey
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)

/** The images of the custom covers are the files of the cover cache, which the image loader reads (decision D12). */
class CustomCoversTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val cache by lazy { CoverCache { folder.root } }

    private val covers by lazy { CustomCovers(cache) }

    @Test
    fun anImageAnotherDeviceUploadedIsWhereTheCoverFetcherReadsIt() {
        val sha256 = CustomCovers.sha256Of(JPEG)

        assertTrue(covers.storeDownloaded(sha256, JPEG))

        assertArrayEquals(JPEG, checkNotNull(cache.getCustomCoverFile(sha256)).readBytes())
        assertEquals(cache.getCustomCoverFile(sha256), covers.file(sha256))
        assertEquals(emptyList<String>(), covers.pending())
    }

    @Test
    fun anImageWhoseBytesDoNotHashToItsNameIsRefused() {
        val other = CustomCovers.sha256Of(byteArrayOf(9))

        assertFalse(covers.storeDownloaded(other, JPEG))

        assertNull(covers.file(other))
    }

    @Test
    fun anImageChosenHereWaitsForItsUploadInTheCoverCache() {
        val sha256 = covers.store(JPEG)

        assertTrue(checkNotNull(cache.getCustomCoverFile(sha256)).isFile)
        assertEquals(listOf(sha256), covers.pending())

        covers.uploaded(sha256)

        assertEquals(emptyList<String>(), covers.pending())
        assertTrue(checkNotNull(covers.file(sha256)).isFile)
    }

    @Test
    fun aForgottenImageLeavesNeitherItsFileNorItsMarker() {
        val sha256 = covers.store(JPEG)

        covers.forget(sha256)

        assertNull(covers.file(sha256))
        assertEquals(emptyList<String>(), covers.pending())
        assertEquals(emptyList<String>(), File(folder.root, "covers/custom").list()?.toList())
    }

    @Test
    fun theImagesOfAnErasedAccountGoAndThoseAnotherProfileNamesStay() = runTest {
        val phone = ProfilesFixture(folder.newFolder("phone"))
        val named = covers.store(JPEG)
        val erased = covers.store(byteArrayOf(5, 6))

        phone.profiles.open(ProfileKey.Account(4))

        val source = SourceRepository(phone.handler).ensureSource("site")
        val novels = NovelRepository(phone.handler)
        val novel = novels.insertNetworkNovel(listOf(networkNovel(sourceId = source))).single()

        novels.update(NovelUpdate(novel.id) { customCover = named })
        phone.profiles.open(ProfileKey.Local)
        covers.forgetUnnamed(ProfileDatabases(phone.files, phone.opener, phone.handler))

        assertTrue(checkNotNull(covers.file(named)).isFile)
        assertNull(covers.file(erased))
        assertEquals(listOf(named), covers.pending())
    }

    @Test
    fun theServerKeepsAJpegPngOrWebpOfAtMostTwoMegabytesAsItIs() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte())
        val webp = "RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".toByteArray(Charsets.US_ASCII)
        val gif = "GIF89a".toByteArray(Charsets.US_ASCII)
        val large = ByteArray(MAX_COVER_BYTES + 1).also { it[0] = 0xFF.toByte() }

        assertEquals("image/jpeg", CustomCovers.typeOf(JPEG))
        assertEquals("image/png", CustomCovers.typeOf(png))
        assertEquals("image/webp", CustomCovers.typeOf(webp))
        assertNull(CustomCovers.typeOf(gif))
        assertTrue(CustomCovers.isSyncable(JPEG))
        assertFalse(CustomCovers.isSyncable(gif))
        assertFalse(CustomCovers.isSyncable(large))
        assertTrue(CustomCovers.isSyncable(large.copyOf(MAX_COVER_BYTES)))
    }
}
