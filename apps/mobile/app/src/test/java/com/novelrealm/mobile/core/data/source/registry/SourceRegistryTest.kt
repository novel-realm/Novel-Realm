package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private val CHIKARI = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = "chikari", name = "Chikari",
    language = "en", baseUrl = "https://chikari.moe", kotlin = "Chikari")

private const val NAME = "lnreader:chikari"

class SourceRegistryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val catalog = MutableStateFlow(ExtensionCatalog(1, SiteUserAgent.BUILT_IN_CHROME_FLOOR, emptyList(),
        listOf(CHIKARI), emptyList()))

    private val added = MutableStateFlow(setOf("chikari"))

    private suspend fun TestScope.registry(): Pair<SourceRegistry, PhoneOfExtensions> {
        val site = SiteStub { SiteAnswer("chikari Chikari en 1.0.0") }
        val phone = PhoneOfExtensions(folder.root, backgroundScope, StandardTestDispatcher(testScheduler), site)
        val link = "https://raw.githubusercontent.com/lnreader/lnreader-plugins/v3/list"

        phone.store.add(phone.store.find(link) as RepositoryLink.Found)
        phone.install(NAME)

        val sites = SiteSources(catalog, added, SourceFactory(OkHttpClient(), folder.root, backgroundScope),
            backgroundScope)

        return SourceRegistry(sites, phone.sources, catalog, backgroundScope) to phone
    }

    @Test
    fun theSameSiteFromTheAppAndFromARepositoryIsTwoSources() = runTest {
        val (registry, _) = registry()
        val all = registry.getCatalogueSources()

        assertEquals(setOf("chikari", NAME), all.mapNotNull { registry.cardOf(it.id)?.key }.toSet())
        assertEquals(2, all.map { it.id }.distinct().size)
        assertEquals(NAME, (registry.ofSite(NAME) as HttpSource).key)
        assertEquals("chikari", (registry.ofSite("chikari") as HttpSource).key)
    }

    @Test
    fun aNovelOfAnExtensionRemovedHasNoSourceUntilItIsBack() = runTest {
        val (registry, phone) = registry()
        val id = HttpSource.generateId(NAME)

        phone.manager.uninstall(NAME)

        assertNull(registry.ofNovel(id, NAME))
        assertEquals(listOf("chikari" to true, NAME to false), registry.rows.first().map { it.key to it.installed })

        phone.install(NAME)

        assertEquals(id, registry.ofNovel(id, NAME)?.id)
        assertEquals(listOf("chikari" to true, NAME to true), registry.rows.first().map { it.key to it.installed })
    }
}
