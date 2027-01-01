package com.novelrealm.mobile.core.data.sitenetwork

import com.novelrealm.mobile.core.data.extension.PhoneOfExtensions
import com.novelrealm.mobile.core.data.extension.repos.RepositoryLink
import com.novelrealm.mobile.core.data.source.SiteAnswer
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.SiteSources
import com.novelrealm.mobile.core.data.source.registry.SourceFactory
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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

/** The extension of a repository that reads the site of [CHIKARI], under its fixed name, and another beside it. */
private const val CHIKARI_EXTENSION = "lnreader:chikari"
private const val ATLAS = "lnreader:atlas"

class RegisteredSourceClientsTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val catalog = MutableStateFlow(ExtensionCatalog.EMPTY)
    private val added = MutableStateFlow(emptySet<String>())

    /** The sources of a phone that holds the extensions [installed]. */
    private suspend fun TestScope.registry(vararg installed: String): SourceRegistry {
        val list = SiteStub { SiteAnswer("chikari Chikari en 1.0.0\natlas Atlas en 1.0.0") }
        val phone = PhoneOfExtensions(folder.root, backgroundScope, StandardTestDispatcher(testScheduler), list)
        val link = "https://raw.githubusercontent.com/lnreader/lnreader-plugins/v3/list"
        val sites = SiteSources(catalog, added, SourceFactory(OkHttpClient(), folder.root, backgroundScope),
            backgroundScope)

        phone.store.add(phone.store.find(link) as RepositoryLink.Found)
        phone.install(*installed)

        return SourceRegistry(sites, phone.sources, catalog, backgroundScope).also { runCurrent() }
    }

    private fun show(vararg sites: SiteDefinition) {
        catalog.value = ExtensionCatalog.EMPTY.copy(sites = sites.toList())
    }

    @Test
    fun aSourceIsFoundByItsIdEvenWhenAnotherKeepsItsHost() = runTest {
        show(CHIKARI.copy(baseUrl = "https://chikari.test"))

        val registry = registry(CHIKARI_EXTENSION)
        val clients = RegisteredSourceClients(catalog, registry)
        val extension = registry.ofSite(CHIKARI_EXTENSION) as HttpSource
        val site = registry.ofSite("chikari") as HttpSource

        assertSame(extension.client, clients.of(extension.id)?.client)
        assertSame(site.client, clients.at("chikari.test")?.client)
        assertNull(clients.of(HttpSource.generateId(ATLAS)))
    }

    @Test
    fun anAddressOfNoSiteOfTheAppGoesToTheExtensionThatReadsIt() = runTest {
        val registry = registry(ATLAS)
        val clients = RegisteredSourceClients(catalog, registry)

        assertSame((registry.ofSite(ATLAS) as HttpSource).client, clients.at("covers.atlas.test")?.client)
        assertNull(clients.at("chikari.test"))
    }

    @Test
    fun theSourceOfASiteIsBuiltOnFirstUseForAnAddressOfItsHosts() = runTest {
        val clients = RegisteredSourceClients(catalog, registry())

        assertNull(clients.at("chikari.moe"))

        show(CHIKARI.copy(coverHosts = listOf("https://www.chikaricdn.example")))

        listOf("chikari.moe", "cdn.chikari.moe", "www.chikaricdn.example").forEach { host ->
            assertEquals("https://chikari.moe/", clients.at(host)?.headers?.get("Referer"))
        }

        assertNull(clients.at("example.org"))
    }

    @Test
    fun theImagesOfASiteAreAskedWhereItsSourceReadsThem() = runTest {
        val clients = RegisteredSourceClients(catalog, registry())

        show(NOVELBIN)

        val client = clients.at("images.novelbin.com")
        val moved = client?.imageUrl?.invoke("https://images.novelbin.com/novel/a.jpg".toHttpUrl())

        assertNotNull(client)
        assertEquals("https://images.nbreader.com/novel/a.jpg", moved.toString())
    }
}
