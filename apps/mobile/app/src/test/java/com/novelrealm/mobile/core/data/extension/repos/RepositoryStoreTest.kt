package com.novelrealm.mobile.core.data.extension.repos

import com.novelrealm.mobile.core.data.extension.LNREADER_LIST
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val RAW = "https://raw.githubusercontent.com"
private const val OTHER = "$RAW/other/novels/main/list"

class RepositoryStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val lists = mutableMapOf(LNREADER_LIST to "alpha Alpha en 1.0.0", OTHER to "alpha Alpha en 1.0.0")
    private var offline = false
    private var now = 0L

    private val site = SiteStub { request ->
        if (offline) throw IOException("Offline")

        lists[request.url.toString()]?.let(::SiteAnswer)
    }

    private fun TestScope.phone() = PhoneOfExtensions(folder.root, backgroundScope,
        StandardTestDispatcher(testScheduler), site, clock = { now })

    private suspend fun PhoneOfExtensions.add(link: String) = store.add(store.find(link) as RepositoryLink.Found)

    private fun PhoneOfExtensions.offered() = manager.listed.value.map { "${it.name} ${it.offer.version}" }

    @Test
    fun aLinkThatIsNoListSaysWhy() = runTest {
        val store = phone().store

        lists[OTHER] = "<html>"

        assertEquals(RepositoryLink.NotALink, store.find("royalroad"))
        assertEquals(RepositoryLink.NotALink, store.find(LNREADER_LIST.replace("https", "http")))
        assertEquals(RepositoryLink.Unreachable, store.find("$RAW/none"))
        assertEquals(RepositoryLink.NotAList, store.find(OTHER))
    }

    @Test
    fun theSameSiteOfTwoRepositoriesIsTwoExtensions() = runTest {
        val phone = phone()

        phone.add(LNREADER_LIST)
        phone.add(OTHER)

        assertEquals(listOf("lnreader:alpha 1.0.0", "other.novels:alpha 1.0.0"), phone.offered())
        assertEquals(listOf("LNReader", "other/novels"), phone.store.read().map { it.title })
    }

    @Test
    fun aNewerLinkToTheSameProjectReplacesTheOneItHad() = runTest {
        val phone = phone()
        val newer = LNREADER_LIST.replace("v3", "v4")

        lists[newer] = "alpha Alpha en 2.0.0"
        phone.add(LNREADER_LIST)
        phone.add(newer)

        assertEquals(listOf(newer), phone().store.read().map { it.link })
        assertEquals(listOf("lnreader:alpha 2.0.0"), phone.offered())
    }

    @Test
    fun aRepositoryThatDoesNotAnswerKeepsItsLastList() = runTest {
        phone().add(LNREADER_LIST)
        offline = true

        val phone = phone()

        assertFalse(phone.store.refresh())
        assertEquals(listOf("lnreader:alpha 1.0.0"), phone.offered())
    }

    @Test
    fun aRepositoryRemovedNoLongerListsAnything() = runTest {
        val phone = phone()

        phone.add(LNREADER_LIST)
        phone.store.remove("lnreader")

        assertEquals(emptyList<String>(), phone.offered())
        assertEquals(emptyList<ExtensionRepository>(), phone().store.read())
    }

    @Test
    fun theRepositoriesAreAskedOnceADayAtMost() = runTest {
        val store = phone().apply { add(LNREADER_LIST) }.store

        val asked = listOf(0, 1, 24, 30, 48).map { hour ->
            now = hour.hours.inWholeMilliseconds
            store.refreshWhenDue()
        }

        assertEquals(listOf(true, false, true, false, true), asked)
    }

    @Test
    fun anOpeningWithoutANetworkLeavesTheCheckOfTheDayToTheNextOne() = runTest {
        val store = phone().apply { add(LNREADER_LIST) }.store

        val asked = listOf(true, false, false).map { isOffline ->
            offline = isOffline
            store.refreshWhenDue()
        }

        assertEquals(listOf(false, true, false), asked)
    }

    @Test
    fun aRepositoryRemovedWhileItAnswersStaysRemoved() = runTest {
        val sent = CompletableDeferred<Unit>()
        val resume = CountDownLatch(1)
        val slow = SiteStub {
            sent.complete(Unit)
            resume.await(10, TimeUnit.SECONDS)

            SiteAnswer("alpha Alpha en 1.0.0")
        }

        val phone = PhoneOfExtensions(folder.root, backgroundScope, StandardTestDispatcher(testScheduler), slow)
        val original = phone().store.find(LNREADER_LIST) as RepositoryLink.Found

        phone.store.add(original)

        val refresh = async { phone.store.refresh() }

        sent.await()
        phone.store.remove("lnreader")
        resume.countDown()
        refresh.await()

        assertEquals(emptyList<String>(), phone.offered())
        assertEquals(emptyList<String>(), phone().also { it.manager.installed() }.offered())
    }

    @Test
    fun theDailyCheckCanFailToWriteWithoutLosingTheList() = runTest {
        val phone = phone()

        phone.add(LNREADER_LIST)
        folder.newFolder("checked")

        assertTrue(phone.store.refreshWhenDue())
        assertEquals(listOf("lnreader:alpha 1.0.0"), phone.offered())
    }

    @Test
    fun twoOpeningsAtOnceAskOnlyOnce() = runTest {
        val phone = phone()

        phone.add(LNREADER_LIST)

        val first = async { phone.store.refreshWhenDue() }
        val second = async { phone.store.refreshWhenDue() }

        assertEquals(1, listOf(first.await(), second.await()).count { it })
    }

    @Test
    fun aListOnAShortLocalHostCanBeAdded() = runTest {
        val phone = phone()
        val link = "https://a/list"

        lists[link] = "alpha Alpha en 1.0.0"
        phone.add(link)

        assertEquals(listOf("a~:alpha 1.0.0"), phone.offered())
    }

    @Test
    fun aNewLinkThatCannotBeSavedLeavesTheOldListWithTheOldLink() = runTest {
        val phone = phone()
        val next = LNREADER_LIST.replace("v3", "v4")

        phone.add(LNREADER_LIST)
        lists[next] = "alpha Alpha en 2.0.0"

        val manifest = folder.root.resolve("repositories.json")
        val previous = manifest.readBytes()

        manifest.delete()
        manifest.mkdir()

        try {
            phone.add(next)
        } catch (_: IOException) {
            // The old file is still there when the phone has no space for its replacement.
            manifest.delete()
            manifest.writeBytes(previous)
        }

        val opened = phone()

        opened.manager.installed()

        assertEquals(listOf(LNREADER_LIST), opened.store.read().map { it.link })
        assertEquals(listOf("lnreader:alpha 1.0.0"), opened.offered())
    }
}
