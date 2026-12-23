package com.novelrealm.mobile.core.data.syncprofile

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.download.DownloadTestbed
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncapply.SyncResponseApplier
import com.novelrealm.mobile.core.data.syncrun.PULL_AFTER_MERGE
import com.novelrealm.mobile.core.data.syncrun.PULL_FIRST
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.FAVORITE_TIME
import com.novelrealm.mobile.core.database.ProfilesFixture
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.profile.ProfileKey
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import java.io.File
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val ACCOUNT = ProfileKey.Account(7)
private val OTHER_ACCOUNT = ProfileKey.Account(8)
private const val DAY_MILLIS = 86_400_000L

/** The steps of a switch, in the order they ran; [stopping] runs during the stop as the end of a job would. */
private class RecordingSteps : ProfileSteps {
    val calls = mutableListOf<String>()
    var stopping: suspend () -> Unit = {}

    override suspend fun stop(profile: ProfileKey) {
        calls += "stop ${profile.name}"
        stopping()
        calls += "stopped ${profile.name}"
    }

    override fun closing(profile: ProfileKey) {
        calls += "notifications ${profile.name}"
    }

    override suspend fun withoutSync(block: suspend () -> Unit) {
        calls += "close and open"
        block()
    }

    override suspend fun opened(profile: ProfileKey) {
        calls += "opened ${profile.name}"
    }

    override fun start(profile: ProfileKey) {
        calls += "start ${profile.name}"
    }

    override fun restart() {
        calls += "restart"
    }

    override fun joined() {
        calls += "joined"
    }
}

/** A phone with its profile files in a folder, switched as the session changes. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Phone(folder: File, scope: TestScope) {
    private val databases = ProfilesFixture(folder)
    val profileFolder = databases.profileFolder
    val opener = databases.opener
    val profiles = databases.profiles
    val handler = databases.handler
    val files = databases.files
    val steps = RecordingSteps()
    val writes = ProfileWrites(profiles, scope.backgroundScope)
    val switcher = ProfileSwitcher(profiles, handler, writes,
        FirstSignIn(profiles, files, opener) { SyncResponseApplier(it, NovelWriteLocks()) }, steps)

    suspend fun addNovel(title: String, read: Int? = null): Long {
        val source = SourceRepository(handler).ensureSource("site")
        val novels = NovelRepository(handler)
        val novel = novels.insertNetworkNovel(listOf(networkNovel(title, source))).single()

        novels.update(NovelUpdate(novel.id) { favoriteAt = FAVORITE_TIME })

        val chapters = (1..3).map { networkChapter(novel.id, it) }

        ChapterListRepository(handler).updateFromRemote(ChapterListChange(added = chapters))
        read?.let { setRead(title, it, true) }

        return novel.id
    }

    suspend fun setRead(title: String, chapter: Int, read: Boolean) {
        val id = chapters(title).getValue("/chapter/$chapter")

        ChapterRepository(handler).update(ChapterUpdate(id) { this.read = read })
    }

    suspend fun finish(title: String, chapter: Int, atMillis: Long) {
        val id = chapters(title).getValue("/chapter/$chapter")

        ChapterRepository(handler).update(ChapterUpdate(id) { finishedAt = Instant.fromEpochMilliseconds(atMillis) })
    }

    suspend fun finishes(): List<Long> = handler.await {
        chapter_finishQueries.getAll().awaitAsList().map { it.finished_at }
    }

    suspend fun favorites(): List<String> = handler.await {
        novelQueries.getFavorites().awaitAsList().map { it.remote_title }.sorted()
    }

    suspend fun readChapters(title: String): List<String> = handler.await {
        val novel = novelQueries.getFavorites().awaitAsList().first { it.remote_title == title }

        chapterQueries.getChaptersByNovelId(novel.id, withRemoved = false).awaitAsList()
            .filter { it.user_read }
            .map { it.remote_url }
            .sorted()
    }

    suspend fun meta(key: String): String? = handler.await { metaQueries.getValue(key).awaitAsOneOrNull() }

    suspend fun pendingNovels(): Int = handler.await { sync_collectQueries.getDirtyNovelIds().awaitAsList().size }

    private suspend fun chapters(title: String): Map<String, Long> = handler.await {
        val novel = novelQueries.getNovelByUrlAndSource(HttpSource.generateId("site"), "/novel/${title.lowercase()}")
            .awaitAsOne()

        chapterQueries.getChaptersByNovelId(novel.id, withRemoved = false).awaitAsList()
            .associate { it.remote_url to it.id }
    }
}

/**
 * The switch of profile of plan 2.12 on the files of a phone: the first sign-in that gives the signed-out file to the
 * account or copies it into the account's, the additive merge, the sign-out that keeps the account's file, and the
 * order of a switch around a queued write, a running job, a notification and the task.
 */
class ProfileSwitcherTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theFirstSignInGivesTheSignedOutFileToTheAccount() = runTest {
        val phone = Phone(folder.root, this)

        phone.switcher.switchTo(ProfileKey.Local)
        phone.addNovel("River", read = 1)
        phone.switcher.switchTo(ACCOUNT)

        assertEquals(listOf(true, false), listOf(phone.files.exists(ACCOUNT), phone.files.exists(ProfileKey.Local)))
        assertEquals(listOf("River"), phone.favorites())
        assertEquals(PULL_AFTER_MERGE, phone.meta(PULL_FIRST))
        assertTrue("joined" in phone.steps.calls)
    }

    @Test
    fun theFirstSignInCopiesTheSignedOutReadingIntoTheAccountsFile() = runTest {
        val phone = Phone(folder.root, this)

        phone.switcher.switchTo(ACCOUNT)
        phone.addNovel("Mountain")
        phone.switcher.switchTo(ProfileKey.Local)
        phone.addNovel("River", read = 2)
        phone.finish("River", 1, DAY_MILLIS)
        phone.finish("River", 1, 2 * DAY_MILLIS)
        phone.switcher.switchTo(ACCOUNT)

        assertEquals(listOf("Mountain", "River"), phone.favorites())
        assertEquals(listOf("/chapter/2"), phone.readChapters("River"))
        assertEquals(listOf(DAY_MILLIS, 2 * DAY_MILLIS), phone.finishes())
        assertFalse(phone.files.exists(ProfileKey.Local))
        assertTrue(phone.pendingNovels() >= 1)
    }

    @Test
    fun aRemovalMadeSignedOutLosesToTheAccountAndAnAdditionIsKept() = runTest {
        val phone = Phone(folder.root, this)

        phone.switcher.switchTo(ACCOUNT)
        phone.addNovel("River", read = 1)
        phone.switcher.switchTo(ProfileKey.Local)
        phone.addNovel("River", read = 1)
        phone.setRead("River", 1, false)
        phone.setRead("River", 3, true)
        phone.switcher.switchTo(ACCOUNT)

        assertEquals(listOf("/chapter/1", "/chapter/3"), phone.readChapters("River"))
    }

    @Test
    fun aSignOutKeepsTheAccountsFile() = runTest {
        val phone = Phone(folder.root, this)

        phone.switcher.switchTo(ACCOUNT)
        phone.addNovel("River")
        phone.switcher.switchTo(ProfileKey.Local)

        assertTrue(phone.files.exists(ACCOUNT))
        assertEquals(emptyList<String>(), phone.favorites())

        phone.switcher.switchTo(ACCOUNT)

        assertEquals(listOf("River"), phone.favorites())
    }

    @Test
    fun aSwitchDrainsTheQueuedWritesWaitsForTheJobsThenStartsTheTaskAgain() = runTest {
        val phone = Phone(folder.root, this)

        phone.switcher.switchTo(ACCOUNT)

        val novel = phone.addNovel("River")
        val queued = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()

        phone.steps.calls.clear()
        phone.steps.stopping = stopped::await
        phone.writes.launch {
            queued.await()
            NovelRepository(phone.handler).update(NovelUpdate(novel) { notes = "queued" })
        }

        val switching = launch { phone.switcher.switchTo(ProfileKey.Local) }

        runCurrent()
        queued.complete(Unit)
        runCurrent()

        assertEquals(listOf("stop 7"), phone.steps.calls)

        phone.writes.launch { NovelRepository(phone.handler).update(NovelUpdate(novel) { notes = "dropped" }) }
        stopped.complete(Unit)
        switching.join()
        phone.switcher.switchTo(ACCOUNT)

        assertEquals(listOf("stop 7", "stopped 7", "notifications 7", "close and open", "opened local",
            "start local", "restart"), phone.steps.calls.take(7))
        assertEquals("queued", phone.handler.await { novelQueries.getNovelById(novel).awaitAsOneOrNull()?.user_notes })
    }

    @Test
    fun aWriteOfAScreenOpenedInOneProfileNeverLandsInTheNextOne() = runTest {
        val phone = Phone(folder.root, this)

        phone.switcher.switchTo(ACCOUNT)

        val accountNovel = phone.addNovel("River")
        val opened = phone.writes.generation()

        phone.switcher.switchTo(ProfileKey.Local)

        val localNovel = phone.addNovel("Mountain")

        phone.writes.launch(opened) {
            NovelRepository(phone.handler).update(NovelUpdate(accountNovel) { notes = "late" })
        }

        runCurrent()

        assertEquals(accountNovel, localNovel)
        assertEquals("", phone.handler.await { novelQueries.getNovelById(localNovel).awaitAsOne().user_notes })
    }

    @Test
    fun aSwitchWaitsForNoSiteAndAnAnswerThatComesAfterItLeavesEveryQueueAlone() = runTest {
        val phone = Phone(folder.root, this)
        val bed = DownloadTestbed.over(DatabaseFixture.open(), backgroundScope,
            UnconfinedTestDispatcher(testScheduler), phone.handler)
        val (novel, chapters) = bed.novelWithChapters(3)
        val answered = CompletableDeferred<Unit>()

        phone.switcher.switchTo(OTHER_ACCOUNT)
        phone.addNovel("Mountain")
        bed.store.addAll(chapters.map { Download(bed.source, novel, it) })
        phone.switcher.switchTo(ACCOUNT)
        phone.addNovel("River")
        phone.steps.stopping = bed.downloader::close
        // A page already arriving, whose read cannot be cancelled
        bed.source.answer = {
            withContext(NonCancellable) { answered.await() }
            "Text"
        }

        bed.manager.downloadChapters(novel, chapters)
        runCurrent()
        launch { phone.switcher.switchTo(OTHER_ACCOUNT) }
        runCurrent()

        assertEquals(listOf(chapters[0].url), bed.source.requests)
        assertEquals(OTHER_ACCOUNT, phone.profiles.session.value?.key)

        answered.complete(Unit)
        runCurrent()

        assertEquals(chapters.map { it.id }, bed.store.restore().map { it.chapterId })

        phone.switcher.switchTo(ACCOUNT)

        assertEquals(chapters.map { it.id }, bed.store.restore().map { it.chapterId })
    }
}
