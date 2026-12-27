package com.novelrealm.mobile.core.data.download.storage

import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import com.novelrealm.mobile.core.database.FAVORITE_TIME
import com.novelrealm.mobile.core.database.ProfilesFixture
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.profile.ProfileKey
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val FIRST = ProfileKey.Account(4)
private val SECOND = ProfileKey.Account(5)
private val URLS = listOf("/chapter/1", "/chapter/2", "/chapter/3")

class HeldOnPhoneTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val phone by lazy { ProfilesFixture(folder.root) }
    private val held by lazy { HeldOnPhone(ProfileDatabases(phone.files, phone.opener, phone.handler)) }
    private val novel = networkNovel()

    /** The novel in the account [profile], in its library when [favorite], its first two chapters listed. */
    private suspend fun holds(profile: ProfileKey, read: Set<String>, favorite: Boolean = true) {
        phone.profiles.open(profile)

        val novels = NovelRepository(phone.handler)
        val source = SourceRepository(phone.handler).ensureSource("site")
        val stored = novels.insertNetworkNovel(listOf(novel.copy(source = source))).single()

        if (favorite) novels.update(NovelUpdate(stored.id) { favoriteAt = FAVORITE_TIME })

        val chapters = ChapterListRepository(phone.handler)
            .updateFromRemote(ChapterListChange(added = (1..2).map { networkChapter(stored.id, it) }))

        ChapterRepository(phone.handler).setRead(chapters.filter { it.url in read }.map { it.id }, read = true)
    }

    /** Bookmarks the chapter at [url] in the account open. */
    private suspend fun bookmark(url: String) {
        val chapters = ChapterRepository(phone.handler)
        val stored = NovelRepository(phone.handler)
            .getNovelByUrlAndSourceId(novel.url, SourceRepository(phone.handler).ensureSource("site"))!!

        chapters.update(ChapterUpdate(chapters.getChapterByUrlAndNovelId(url, stored.id)!!.id) { bookmark = true })
    }

    private suspend fun left(): Set<String> =
        held.of(SourceRepository(phone.handler).ensureSource("site"), novel.url, URLS)

    @Test
    fun aChapterStaysForEachAccountThatHasTheNovelAndHasNotReadIt() = runTest {
        holds(SECOND, read = setOf("/chapter/1"))
        holds(FIRST, read = URLS.toSet())

        // The list of the accounts does not hold the third chapter yet: neither has read it
        assertEquals(setOf("/chapter/2", "/chapter/3"), left())
    }

    @Test
    fun aBookmarkOfAnotherAccountHoldsAChapterItHasReadAndOneOfTheAccountOpenDoesNot() = runTest {
        holds(SECOND, read = URLS.toSet())
        bookmark("/chapter/1")
        holds(FIRST, read = URLS.toSet())
        bookmark("/chapter/2")

        assertEquals(setOf("/chapter/1", "/chapter/3"), left())
    }

    @Test
    fun anAccountWithoutTheNovelInItsLibraryHoldsNoFile() = runTest {
        holds(SECOND, read = emptySet(), favorite = false)
        phone.profiles.open(FIRST)

        assertEquals(emptySet<String>(), left())
    }

    @Test
    fun anErasedAccountHoldsNoFile() = runTest {
        holds(SECOND, read = emptySet())
        phone.profiles.open(FIRST)

        val before = left()

        phone.files.delete(SECOND)

        assertEquals(URLS.toSet() to emptySet<String>(), before to left())
    }
}
