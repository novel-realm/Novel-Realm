package com.novelrealm.mobile.core.data.synccover

import android.content.Context
import android.net.Uri
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.File
import java.util.Base64
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Two WebP images of one colour. */
private val FIRST = Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAYAAAAdQlCIXpf+BiOh/AAA=")
private val SECOND = Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAYAAAAdQlKIUuf+BiOh/AAA=")
private val NOW = Instant.fromEpochMilliseconds(1_800_000_000_000)

private object FixedClock : Clock {
    override fun now(): Instant = NOW
}

/** Mihon's edit of a cover, written through the funnel so that the sync carries it, and its image sent at once. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class EditCustomCoverTest {

    private val io = UnconfinedTestDispatcher()

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Context = RuntimeEnvironment.getApplication()

    private val cache by lazy { CoverCache { folder.root } }

    private val covers by lazy { CustomCovers(cache) }

    private var uploads = 0

    private fun editor(fixture: DatabaseFixture) = EditCustomCover(covers, NovelRepository(fixture.handler),
        PickedCover(context, CardMediaRepository(context, io), io),
        { uploads++ }, io, FixedClock)

    private fun picture(bytes: ByteArray): Uri = Uri.fromFile(folder.newFile().apply { writeBytes(bytes) })

    @Test
    fun aCoverChosenForALibraryNovelIsStampedMarkedForTheSyncAndSentAtOnce() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()

        assertTrue(editor(fixture).edit(novel, picture(FIRST)))

        val row = fixture.database.novelQueries.getNovelById(novel.id).executeAsOne()
        val hash = CustomCovers.sha256Of(FIRST)

        assertEquals(hash, row.user_cover)
        assertTrue(row.sync_dirty)
        assertTrue(row.user_cover_modified_at > 0)
        assertEquals(NOW, row.state_cover_last_modified)
        assertEquals(listOf(hash), covers.pending())
        assertTrue(checkNotNull(cache.getCustomCoverFile(hash)).isFile)
        assertEquals(1, uploads)
    }

    @Test
    fun aNovelOutsideTheLibraryKeepsTheCoverOfItsSiteAsInMihon() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel(favorite = false)

        assertFalse(editor(fixture).edit(novel, picture(FIRST)))

        assertNull(fixture.database.novelQueries.getNovelById(novel.id).executeAsOne().user_cover)
        assertEquals(emptyList<String>(), covers.pending())
        assertEquals(0, uploads)
    }

    @Test
    fun anImageThatCannotBeReadLeavesTheCoverAndSendsNothing() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()

        assertFalse(editor(fixture).edit(novel, Uri.fromFile(File(folder.root, "missing.jpg"))))

        assertNull(fixture.database.novelQueries.getNovelById(novel.id).executeAsOne().user_cover)
        assertEquals(emptyList<String>(), covers.pending())
        assertEquals(0, uploads)
    }

    @Test
    fun aReplacedOrDeletedCoverLeavesItsImageOnlyWhileAnotherNovelNamesIt() = runTest {
        val fixture = DatabaseFixture.open()
        val edits = editor(fixture)
        val river = fixture.novel()
        val lake = fixture.novel("A Lake")
        val first = CustomCovers.sha256Of(FIRST)

        edits.edit(river, picture(FIRST))
        edits.edit(lake, picture(FIRST))
        edits.edit(NovelRepository(fixture.handler).getNovelById(river.id), picture(SECOND))

        assertTrue(checkNotNull(covers.file(first)).isFile)

        edits.delete(NovelRepository(fixture.handler).getNovelById(lake.id))

        val row = fixture.database.novelQueries.getNovelById(lake.id).executeAsOne()

        assertNull(row.user_cover)
        assertNotEquals(0L, row.user_cover_modified_at)
        assertNull(covers.file(first))
        assertEquals(listOf(CustomCovers.sha256Of(SECOND)), covers.pending())
    }
}
