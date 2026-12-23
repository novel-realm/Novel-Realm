package com.novelrealm.mobile.di

import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.chikari.ChikariSource
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.readnovelfull.NovelBinSource
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.sitenetwork.sites.SiteHeaders
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val CHIKARI = SiteDefinition(
    schema = 1,
    revision = 1,
    minAppEngine = 1,
    key = "chikari",
    name = "Chikari",
    language = "en",
    baseUrl = "https://chikari.moe",
    kotlin = "Chikari",
)

private val NOVELBIN =
    CHIKARI.copy(key = "novelbin", name = "NovelBin", baseUrl = "https://novelbin.com", kotlin = "NovelBin")

class ExtensionsGraphTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theUserAgentFollowsTheChromeFloorOfTheNewestIndex() = runTest {
        val catalog = MutableStateFlow(ExtensionCatalog.EMPTY.copy(userAgentChromeFloor = 160))
        val userAgent = SiteUserAgent({ 120 })

        backgroundScope.followChromeFloor(catalog, userAgent)
        runCurrent()

        val first = userAgent.default()

        catalog.value = catalog.value.copy(userAgentChromeFloor = 171)
        runCurrent()

        assertTrue("Chrome/160.0.0.0" in first)
        assertTrue("Chrome/171.0.0.0" in userAgent.default())
    }

    @Test
    fun theWebViewOpensThePagesOfASiteWithTheHeadersOfItsSource() = runTest {
        val filters = FilterDataCache(File(folder.root, "chikari.json"), backgroundScope)
        val source = ChikariSource(CHIKARI, OkHttpClient(), filters)
        val sources = MutableStateFlow(emptyMap<Long, CatalogueSource>())
        val headers = SiteHeaders()

        backgroundScope.registerSourceHeaders(sources, headers)
        sources.value = mapOf(source.id to source)
        runCurrent()

        assertEquals("https://chikari.moe/", headers.forWebView("https://chikari.moe/novels/a-river/1")["Referer"])
    }

    @Test
    fun theImagesOfASiteGoThroughTheClientOfItsSourceBuiltOnFirstUse() = runTest {
        val filters = FilterDataCache(File(folder.root, "chikari.json"), backgroundScope)
        val source = ChikariSource(CHIKARI, OkHttpClient(), filters)
        val built = mutableListOf<String>()
        val catalog = MutableStateFlow(ExtensionCatalog.EMPTY)
        val clients = sourceClients(catalog) { key -> source.takeIf { key == "chikari" }.also { built += key } }

        assertNull(clients("chikari.moe"))

        catalog.value = ExtensionCatalog.EMPTY.copy(sites = listOf(CHIKARI))

        assertSame(source.client, clients("cdn.chikari.moe")?.client)
        assertEquals("https://chikari.moe/", clients("chikari.moe")?.headers?.get("Referer"))
        assertNull(clients("example.org"))
        assertEquals(listOf("chikari", "chikari"), built)
    }

    @Test
    fun aCoverServedByAnotherHostTheSiteNamesIsAskedWithTheHeadersOfItsSource() = runTest {
        val filters = FilterDataCache(File(folder.root, "chikari.json"), backgroundScope)
        val source = ChikariSource(CHIKARI, OkHttpClient(), filters)
        val site = CHIKARI.copy(coverHosts = listOf("https://www.chikaricdn.example"))
        val catalog = MutableStateFlow(ExtensionCatalog.EMPTY.copy(sites = listOf(site)))

        val clients = sourceClients(catalog) { key -> source.takeIf { key == "chikari" } }

        assertEquals("https://chikari.moe/", clients("www.chikaricdn.example")?.headers?.get("Referer"))
        assertEquals(listOf("chikari.moe"), source.hosts)
    }

    @Test
    fun theImagesOfASiteAreAskedWhereItsSourceReadsThem() = runTest {
        val filters = FilterDataCache(File(folder.root, "novelbin.json"), backgroundScope)
        val source = NovelBinSource(NOVELBIN, OkHttpClient(), filters)
        val catalog = MutableStateFlow(ExtensionCatalog.EMPTY.copy(sites = listOf(NOVELBIN)))
        val clients = sourceClients(catalog) { key -> source.takeIf { key == "novelbin" } }
        val stored = "https://images.novelbin.com/novel/a.jpg".toHttpUrl()

        val moved = clients("images.novelbin.com")?.imageUrl?.invoke(stored)

        assertEquals("https://images.nbreader.com/novel/a.jpg", moved.toString())
    }
}
