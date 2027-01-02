package com.novelrealm.mobile.core.data.sitenetwork

import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.SourceRegistry
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.sitenetwork.images.SiteHosts
import com.novelrealm.mobile.core.sitenetwork.images.SourceClient
import com.novelrealm.mobile.core.sitenetwork.images.SourceClients
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.StateFlow

/**
 * What the sources of the [registry] read their sites with. An address without its source is first one of the sites of
 * the [catalog], whose source is built on first use as for a novel of the library, then one of a source the member
 * added. The hosts of the sites are read again when the catalog changes.
 */
class RegisteredSourceClients(
    private val catalog: StateFlow<ExtensionCatalog>,
    private val registry: SourceRegistry,
) : SourceClients {

    private val hosts = AtomicReference<Pair<ExtensionCatalog, SiteHosts>?>()

    override suspend fun of(sourceId: Long): SourceClient? = registry.get(sourceId)?.client()

    override fun at(host: String): SourceClient? =
        (siteHosts().siteAt(host)?.let(registry::sourceOfSite) ?: addedAt(host))?.client()

    private fun addedAt(host: String): CatalogueSource? {
        val added = registry.getOnlineSources().associateBy { it.id.toString() }

        return SiteHosts(added.mapValues { (_, source) -> listOf(source.baseUrl) }).siteAt(host)?.let(added::get)
    }

    private fun siteHosts(): SiteHosts {
        val current = catalog.value

        return hosts.get()?.takeIf { it.first === current }?.second
            ?: SiteHosts(current.sites.associate { it.key to listOf(it.baseUrl) + it.mirrors + it.coverHosts })
                .also { hosts.set(current to it) }
    }

    private fun CatalogueSource.client(): SourceClient? = (this as? HttpSource)?.let { source ->
        SourceClient(source.client, source.headers) { url -> (source as? KeiSource)?.imageUrl(url) ?: url }
    }
}
