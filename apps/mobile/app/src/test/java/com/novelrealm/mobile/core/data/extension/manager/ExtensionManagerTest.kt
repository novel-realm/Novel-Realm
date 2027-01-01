package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.extension.BROKEN_CODE
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.TestExtensionSource
import com.novelrealm.mobile.core.data.extension.identity.FormerNames
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.online.HttpSource
import java.net.HttpURLConnection.HTTP_PARTIAL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val LINK = "https://raw.githubusercontent.com/lnreader/lnreader-plugins/v3/list"

class ExtensionManagerTest {

    @get:Rule
    val folder = TemporaryFolder()

    private var list = "alpha Alpha en 1.0.0\nbeta Beta fr 1.0.0"
    private val codes = mutableMapOf("/alpha" to "one", "/beta" to "one")

    private val site = SiteStub { request ->
        if (request.url.host == "files.test") codes[request.url.encodedPath]?.let(::SiteAnswer) else SiteAnswer(list)
    }

    private fun TestScope.phone(names: FormerNames = FormerNames()) =
        PhoneOfExtensions(folder.root, backgroundScope, StandardTestDispatcher(testScheduler), site, names)

    private suspend fun TestScope.phoneWith(vararg extensions: String): PhoneOfExtensions {
        val phone = phone()

        phone.store.add(phone.store.find(LINK) as RepositoryLink.Found)
        phone.install(*extensions)

        return phone
    }

    private suspend fun PhoneOfExtensions.running() = manager.installed()
        .associate { it.extension.name to (it.sources.single() as TestExtensionSource).code }

    @Test
    fun anExtensionInstalledIsStillThereWhenTheAppOpensAgain() = runTest {
        phoneWith("lnreader:alpha")

        val source = phone().sources.get(HttpSource.generateId("lnreader:alpha"))

        assertEquals("Alpha", source?.name)
        assertEquals("lnreader:alpha", source?.key)
    }

    @Test
    fun anUpdateWaitsForTheMemberThenKeepsTheNameOfTheSource() = runTest {
        val phone = phoneWith("lnreader:alpha", "lnreader:beta")

        list = "alpha Alpha en 2.0.0\nbeta Beta fr 1.0.0"
        codes["/alpha"] = "two"
        phone.store.refresh()

        assertEquals(setOf("lnreader:alpha"), phone.manager.updates.first())
        assertEquals("one", phone.running()["lnreader:alpha"])

        phone.install("lnreader:alpha")

        assertEquals(emptySet<String>(), phone.manager.updates.first())
        assertEquals(mapOf("lnreader:alpha" to "two", "lnreader:beta" to "one"), phone.running())
    }

    @Test
    fun aNovelReadDuringAnUpdateGoesOnAndItsNextChapterComesFromTheNewVersion() = runTest {
        val phone = phoneWith("lnreader:alpha")
        val chapter = SChapter("/c/1", "Chapter 1")
        val read = suspend { phone.sources.get(HttpSource.generateId("lnreader:alpha"))?.getChapterText(chapter) }
        val open = phone.manager.installed().single().sources.single()

        list = "alpha Alpha en 2.0.0"
        codes["/alpha"] = "two"
        phone.store.refresh()
        phone.manager.install("lnreader:alpha")

        assertEquals("one", read())

        phone.manager.steps.first { it.isEmpty() }

        assertEquals("two", read())
        assertEquals("one", open.getChapterText(chapter))
        assertEquals(mapOf("lnreader:alpha" to "two"), phone().running())
        assertEquals(1, folder.root.walk().count { it.name.startsWith("code-") })
    }

    @Test
    fun anUpdateThatDoesNotStartOrDoesNotArriveLeavesTheVersionInstalled() = runTest {
        val phone = phoneWith("lnreader:alpha", "lnreader:beta")

        list = "alpha Alpha en 2.0.0\nbeta Beta fr 2.0.0"
        codes["/alpha"] = BROKEN_CODE
        codes.remove("/beta")
        phone.store.refresh()
        phone.install("lnreader:alpha", "lnreader:beta")

        assertEquals(InstallStep.Failed("It does not start"), phone.manager.steps.value["lnreader:alpha"])
        assertEquals(InstallStep.Failed(), phone.manager.steps.value["lnreader:beta"])
        assertEquals(mapOf("lnreader:alpha" to "one", "lnreader:beta" to "one"), phone.running())
        assertEquals(phone.running(), phone().running())
    }

    @Test
    fun anExtensionThatNoLongerLoadsSaysWhyAndTheOthersGoOn() = runTest {
        phoneWith("lnreader:alpha", "lnreader:beta")
        phone().files.placeOf(phone().manager.installed().first().extension).code.delete()

        val loaded = phone().manager.installed().associateBy { it.extension.name }

        assertNotNull(loaded.getValue("lnreader:alpha").failure)
        assertNull(loaded.getValue("lnreader:beta").failure)
        assertEquals(1, loaded.getValue("lnreader:beta").sources.size)
    }

    @Test
    fun anExtensionRemovedLeavesNothingBehind() = runTest {
        val phone = phoneWith("lnreader:alpha")

        phone.manager.uninstall("lnreader:alpha")

        assertNull(phone.sources.get(HttpSource.generateId("lnreader:alpha")))
        assertEquals(emptyList<LoadedExtension>(), phone().manager.installed())
        assertEquals("lnreader:alpha", phone.engine.released.last())
    }

    @Test
    fun anExtensionRemovedWhileItIsUpdatedStaysRemoved() = runTest {
        val phone = phoneWith("lnreader:alpha")

        list = "alpha Alpha en 2.0.0"
        phone.store.refresh()
        phone.manager.install("lnreader:alpha")
        phone.manager.uninstall("lnreader:alpha")
        runCurrent()

        assertEquals(emptyList<LoadedExtension>(), phone.manager.installed())
        assertEquals(emptyMap<String, InstallStep>(), phone.manager.steps.value)
    }

    @Test
    fun theListsAreReadBeforeTheExtensionsInstalledAreGiven() = runTest {
        phoneWith("lnreader:alpha")

        val phone = phone()

        phone.manager.installed()

        assertEquals(listOf("lnreader:alpha", "lnreader:beta"), phone.manager.listed.value.map { it.name })
    }

    @Test
    fun anExtensionItsAuthorRenamedKeepsItsFirstNameAndAnswersToBoth() = runTest {
        phoneWith("lnreader:alpha")
        list = "alpha-api Alpha en 2.0.0"

        val phone = phone(FormerNames(mapOf("lnreader:alpha-api" to "lnreader:alpha")))

        phone.store.refresh()

        val source = phone.sources.get(HttpSource.generateId("lnreader:alpha-api"))

        assertEquals(setOf("lnreader:alpha"), phone.manager.updates.first())
        assertEquals(HttpSource.generateId("lnreader:alpha"), source?.id)
    }

    @Test
    fun anInstallationTheMemberStopsInstallsNothing() = runTest {
        val phone = phone()

        phone.store.add(phone.store.find(LINK) as RepositoryLink.Found)
        phone.manager.install("lnreader:alpha")
        phone.manager.cancel("lnreader:alpha")
        runCurrent()

        assertEquals(emptyMap<String, InstallStep>(), phone.manager.steps.value)
        assertEquals(emptyList<LoadedExtension>(), phone.manager.installed())
    }

    @Test
    fun twoRequestsForOneExtensionFinishWithOneDownload() = runTest {
        val lifetime = Job()
        val dispatcher = StandardTestDispatcher(testScheduler)
        val phone = PhoneOfExtensions(folder.root, CoroutineScope(lifetime), dispatcher, site)

        phone.store.add(phone.store.find(LINK) as RepositoryLink.Found)
        phone.install("lnreader:alpha", "lnreader:alpha")
        runCurrent()
        lifetime.complete()

        assertEquals(mapOf("lnreader:alpha" to "one"), phone.running())
        assertEquals(1, site.paths.count { it == "/alpha" })
        assertEquals(true, lifetime.isCompleted)
    }

    @Test
    fun cancellationAsTheDownloadEndsLeavesTheInstalledVersion() = runTest {
        val phone = phoneWith("lnreader:alpha")

        list = "alpha Alpha en 2.0.0"
        codes["/alpha"] = "two"
        phone.store.refresh()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            phone.manager.steps.first { it["lnreader:alpha"] == InstallStep.Installing }
            phone.manager.cancel("lnreader:alpha")
        }

        phone.install("lnreader:alpha")

        assertEquals("one", phone().running()["lnreader:alpha"])
    }

    @Test
    fun aPartialDownloadCannotReplaceTheInstalledProgram() = runTest {
        phoneWith("lnreader:alpha")

        val partial = SiteStub { request ->
            if (request.url.host == "files.test") SiteAnswer("two", HTTP_PARTIAL)
            else SiteAnswer("alpha Alpha en 2.0.0")
        }

        val phone = PhoneOfExtensions(folder.root, backgroundScope, StandardTestDispatcher(testScheduler), partial)

        phone.store.refresh()
        phone.install("lnreader:alpha")

        assertEquals(InstallStep.Failed(), phone.manager.steps.value["lnreader:alpha"])
        assertEquals("one", phone().running()["lnreader:alpha"])
    }

    @Test
    fun aRestartFreesTheSpaceOfAnInterruptedUpdateAndKeepsTheInstalledCodeAndSettings() = runTest {
        val phone = phoneWith("lnreader:alpha")
        val installed = phone.manager.installed().single().extension
        val place = phone.files.placeOf(installed)

        place.folder.resolve("storage.json").writeText("settings")
        place.folder.resolve("code-unpublished").writeText("two")
        place.folder.resolve("extension.json123.part").writeText("unfinished")

        val reopened = phone()

        assertEquals("one", reopened.running()["lnreader:alpha"])
        assertEquals("settings", place.folder.resolve("storage.json").readText())
        assertEquals(setOf(place.code.name, "extension.json", "storage.json"), place.folder.list()?.toSet())
    }
}
