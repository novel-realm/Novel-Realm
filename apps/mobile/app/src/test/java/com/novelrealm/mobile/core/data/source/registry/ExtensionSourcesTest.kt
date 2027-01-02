package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.extension.ListedExtensions
import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.addLnReader
import com.novelrealm.mobile.core.data.extension.identity.FormerNames
import com.novelrealm.mobile.core.data.source.online.HttpSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val ALPHA = "lnreader:alpha"
private const val RENAMED = "lnreader:alpha-api"

/** The library `home` is a server of the reader, and the author of `alpha` calls it `alpha-api` since. */
private val LISTED = ListedExtensions("alpha-api Alpha all 1.0.0\nhome Home en 1.0.0 personal",
    FormerNames(mapOf(RENAMED to ALPHA)))

class ExtensionSourcesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private suspend fun TestScope.phone(): PhoneOfExtensions =
        LISTED.phone(folder.root, backgroundScope, StandardTestDispatcher(testScheduler)).also { it.addLnReader() }

    @Test
    fun anExtensionNobodyInstalledStillNamesItsSource() = runTest {
        val rows = phone().sources.rows.first()

        assertEquals(listOf(ALPHA, RENAMED, "lnreader:home"), rows.map { it.key })
        assertEquals(listOf("Alpha", "Alpha", "Home"), rows.map { it.name })
        assertEquals(setOf(false), rows.map { it.installed }.toSet())
    }

    @Test
    fun anExtensionInstalledThenRemovedKeepsItsNameAndIsBackWhenInstalledAgain() = runTest {
        val phone = phone()

        suspend fun alpha() = phone.sources.rows.first().single { it.key == ALPHA }.let { it.name to it.installed }

        phone.install(ALPHA)

        val installed = alpha()

        phone.manager.uninstall(ALPHA)

        val removed = alpha()

        phone.install(ALPHA)

        assertEquals(listOf("Alpha" to true, "Alpha" to false, "Alpha" to true), listOf(installed, removed, alpha()))
    }

    @Test
    fun aSourceIsFoundWithItsCardUnderEachNameItsExtensionHad() = runTest {
        val sources = phone().also { it.install(ALPHA) }.sources
        val former = HttpSource.generateId(RENAMED)

        assertEquals(ALPHA, sources.get(former)?.key)
        assertEquals(ALPHA, sources.atHand(former)?.key)
        assertEquals(sources.cardOf(HttpSource.generateId(ALPHA)), sources.cardOf(former))
        assertEquals("all", sources.get(former)?.lang)
        assertNull(sources.cardOf(HttpSource.generateId("lnreader:home")))
    }

    @Test
    fun theLibraryOfTheReaderIsPersonalWhetherItsExtensionIsHereOrNot() = runTest {
        val phone = phone()
        val names = listOf(ALPHA, RENAMED, "lnreader:home", "lnreader:unknown")
        val listed = names.map(phone.sources::isPersonal)

        phone.install(ALPHA, "lnreader:home")

        assertEquals(listOf(false, false, true, false), listed)
        assertEquals(listed, names.map(phone.sources::isPersonal))
    }
}
