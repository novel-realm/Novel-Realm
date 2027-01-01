package com.novelrealm.mobile.di

import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.chikari.ChikariSource
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.sitenetwork.sites.SiteHeaders
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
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
}
