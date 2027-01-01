package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.extension.identity.FormerNames
import com.novelrealm.mobile.core.data.extension.manager.ExtensionManager
import com.novelrealm.mobile.core.data.extension.manager.LoadedExtension
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.siteicon.LinkedIcon
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/** The sources of the extensions installed from the repositories, by id. */
class ExtensionSources(private val manager: ExtensionManager, private val names: FormerNames = FormerNames()) {

    val sources: Flow<Map<Long, HttpSource>> = manager.loaded.map { sourcesOf(it.orEmpty()) }

    val rows: Flow<List<SourceRow>> = manager.loaded.filterNotNull().map { loaded ->
        loaded.filter { it.failure == null }.flatMap { it.rows() }
    }

    /** The logo of each extension by its name. */
    val logos: Flow<Map<String, SiteIcon>> = manager.loaded.map { loaded ->
        loaded.orEmpty().mapNotNull { one -> one.logo()?.let { one.extension.name to it } }.toMap()
    }

    /** The source of the number [sourceId], or of another name its extension had, once the phone was read. */
    suspend fun get(sourceId: Long): HttpSource? = find(manager.installed(), sourceId)

    suspend fun all(): List<HttpSource> = manager.installed().flatMap { it.sources }

    /** As [get], from the extensions at hand alone, for a caller that cannot wait. */
    fun atHand(sourceId: Long): HttpSource? = find(manager.loaded.value.orEmpty(), sourceId)

    fun cardOf(sourceId: Long): SourceCard? = manager.loaded.value.orEmpty()
        .firstOrNull { loaded -> loaded.sources.any { it.id == sourceId } }?.let { loaded ->
            val (name, _, _, offer) = loaded.extension

            SourceCard(name, name, offer.rating, loaded.logo(), offer.personal)
        }

    private fun find(loaded: List<LoadedExtension>, sourceId: Long): HttpSource? = sourcesOf(loaded)[sourceId]
        ?: loaded.firstOrNull { sourceId in it.formerIds() }?.sources?.firstOrNull()

    private fun sourcesOf(loaded: List<LoadedExtension>) = loaded.flatMap { it.sources }.associateBy { it.id }

    private fun LoadedExtension.logo(): SiteIcon? = extension.offer.icon?.let(::LinkedIcon)

    private fun LoadedExtension.formerIds() = names.allOf(extension.name).map(HttpSource::generateId)

    // Each name an extension had keeps a row of its own: the novels stored under it are still those of that name on
    // the account.
    private fun LoadedExtension.rows() = names.allOf(extension.name).map { name ->
        SourceRow(name, name, extension.offer.title, extension.offer.language)
    }
}
