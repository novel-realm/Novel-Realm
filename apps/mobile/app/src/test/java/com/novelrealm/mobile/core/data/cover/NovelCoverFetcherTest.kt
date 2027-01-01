package com.novelrealm.mobile.core.data.cover

import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.disk.DiskCache
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.serviceLoaderEnabled
import com.novelrealm.mobile.core.data.novel.NovelCover
import com.novelrealm.mobile.core.sitenetwork.images.SourceClient
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import kotlin.time.Instant
import kotlinx.coroutines.runBlocking
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

private const val COVER = "https://alpha.example.org/covers/river.jpg"

private const val SOURCE_ID = 7L

private val IMAGE = byteArrayOf(9, 8, 7, 6)

private val CUSTOM = byteArrayOf(1, 1, 2, 3, 5)

/** What the source of the covers of the tests reads its site with. */
private val SOURCE = SourceClient(OkHttpClient(), Headers.headersOf("Referer", "https://alpha.example.org/"))

/** The covers as Mihon fetches them: a library novel's kept in the cover cache, its custom cover first. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class NovelCoverFetcherTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context = RuntimeEnvironment.getApplication()

    private val requests = mutableListOf<Request>()

    private val calls = OkHttpClient.Builder().addInterceptor { chain ->
        requests += chain.request()

        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
            .body(IMAGE.toResponseBody("image/jpeg".toMediaType())).build()
    }.build()

    private val coverCache by lazy { CoverCache { folder.newFolder("files") } }

    private val fetching by lazy {
        CoverFetching(lazy { calls }, coverCache) { id -> SOURCE.takeIf { id == SOURCE_ID } }
    }

    private val loader by lazy {
        ImageLoader.Builder(context).serviceLoaderEnabled(false)
            .diskCache { DiskCache.Builder().directory(folder.newFolder("disk").toOkioPath()).build() }
            .components { add(NovelCoverKeyer.forNovelCover()) }
            .build()
    }

    private fun cover(favorite: Boolean, customCover: String? = null) =
        NovelCover(1, SOURCE_ID, favorite, COVER, Instant.fromEpochMilliseconds(1), customCover)

    private fun fetch(cover: NovelCover): SourceFetchResult = runBlocking {
        NovelCoverFetcher.novelCoverFactory(fetching).create(cover, Options(context), loader).fetch()
            as SourceFetchResult
    }

    private fun SourceFetchResult.bytes(): ByteArray = source.use { it.source().readByteArray() }

    @Test
    fun aLibraryCoverIsAskedOnceAsAnImageOfItsSourceThenReadFromTheCoverCache() {
        val first = fetch(cover(favorite = true))
        val second = fetch(cover(favorite = true))

        assertArrayEquals(IMAGE, first.bytes())
        assertArrayEquals(IMAGE, second.bytes())
        assertEquals(DataSource.DISK, second.dataSource)
        assertEquals(1, requests.size)
        assertSame(SOURCE, requests.single().tag(SourceClient::class.java))
        assertTrue(checkNotNull(coverCache.getCoverFile(COVER)).exists())
    }

    @Test
    fun aBrowsedCoverStaysInTheImageCacheAndJoinsTheCoverCacheWithTheNovel() {
        val browsed = fetch(cover(favorite = false))

        assertArrayEquals(IMAGE, browsed.bytes())
        assertFalse(checkNotNull(coverCache.getCoverFile(COVER)).exists())

        val added = fetch(cover(favorite = true))

        assertArrayEquals(IMAGE, added.bytes())
        assertEquals(1, requests.size)
        assertTrue(checkNotNull(coverCache.getCoverFile(COVER)).exists())
    }

    @Test
    fun aLibraryNovelsCustomCoverTakesThePlaceOfTheSitesWithoutAnyRequest() {
        val hash = coverCache.setCustomCoverToCache(CUSTOM.inputStream())

        val custom = fetch(cover(favorite = true, customCover = hash))
        val browsed = fetch(cover(favorite = false, customCover = hash))

        assertArrayEquals(CUSTOM, custom.bytes())
        assertArrayEquals(IMAGE, browsed.bytes())
        assertEquals(1, requests.size)
    }

    @Test
    fun theKeyOfACoverIsItsCustomCoverInTheLibraryElseItsAddress() {
        assertEquals("$COVER;${Instant.fromEpochMilliseconds(1)}", coverKey(cover(favorite = false, "abc")))
        assertEquals("abc;${Instant.fromEpochMilliseconds(1)}", coverKey(cover(favorite = true, "abc")))
    }
}
