package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.extension.identity.FormerNames
import com.novelrealm.mobile.core.data.extension.manager.ExtensionManager
import com.novelrealm.mobile.core.data.extension.manager.LoadedExtension
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.siteicon.LinkedIcon
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map

/** The sources of the extensions installed from the repositories, by id. */
class ExtensionSources(private val manager: ExtensionManager, private val names: FormerNames = FormerNames()) {

    val sources: Flow<Map<Long, HttpSource>> = manager.loaded.map { sourcesOf(it.orEmpty()) }

    /**
     * The extensions installed, then those the repositories list, as Mihon names a missing source after its
     * repository: a novel another phone brings is under the name of its source before anyone installs it here.
     */
    val rows: Flow<List<SourceRow>> = combine(manager.loaded.filterNotNull(), manager.listed) { loaded, listed ->
        val here = loaded.flatMap { rowsOf(it.extension.name, it.extension.offer, installed = it.failure == null) }
        val keys = here.mapTo(HashSet()) { it.key }

        here + listed.flatMap { rowsOf(it.name, it.offer, installed = false) }.filterNot { it.key in keys }
    }.distinctUntilChanged()

    /** The logo of each extension by each name it had. */
    val logos: Flow<Map<String, SiteIcon>> = manager.loaded.map { loaded ->
        loaded.orEmpty().flatMap { one ->
            one.logo()?.let { logo -> names.allOf(one.extension.name).map { it to logo } }.orEmpty()
        }.toMap()
    }

    /** The source of the number [sourceId], or of another name its extension had, once the phone was read. */
    suspend fun get(sourceId: Long): HttpSource? = find(manager.installed(), sourceId)

    suspend fun all(): List<HttpSource> = manager.installed().flatMap { it.sources }

    /** As [get], from the extensions at hand alone, for a caller that cannot wait. */
    fun atHand(sourceId: Long): HttpSource? = find(manager.loaded.value.orEmpty(), sourceId)

    fun cardOf(sourceId: Long): SourceCard? = giving(manager.loaded.value.orEmpty(), sourceId)?.let { loaded ->
        val (name, _, _, offer) = loaded.extension

        SourceCard(name, name, offer.rating, loaded.logo(), offer.personal)
    }

    /** Whether [key] is a server of the reader, as its extension says, or its repository while it is not here. */
    fun isPersonal(key: String): Boolean {
        val here = manager.loaded.value.orEmpty().asSequence().map { it.extension.name to it.extension.offer }
        val offered = manager.listed.value.asSequence().map { it.name to it.offer }

        return (here + offered).firstOrNull { (name, _) -> key in names.allOf(name) }?.second?.personal == true
    }

    private fun find(loaded: List<LoadedExtension>, sourceId: Long): HttpSource? =
        giving(loaded, sourceId)?.sources?.let { all -> all.firstOrNull { it.id == sourceId } ?: all.first() }

    /** The extension of [loaded] that gives the source [sourceId], under its name or under another one it had. */
    private fun giving(loaded: List<LoadedExtension>, sourceId: Long): LoadedExtension? =
        loaded.firstOrNull { one -> one.sources.any { it.id == sourceId } }
            ?: loaded.firstOrNull { it.sources.isNotEmpty() && sourceId in it.formerIds() }

    private fun sourcesOf(loaded: List<LoadedExtension>) = loaded.flatMap { it.sources }.associateBy { it.id }

    private fun LoadedExtension.logo(): SiteIcon? = extension.offer.icon?.let(::LinkedIcon)

    private fun LoadedExtension.formerIds() = names.allOf(extension.name).map(HttpSource::generateId)

    // Each name an extension had keeps a row of its own: the novels stored under it are still those of that name on
    // the account.
    private fun rowsOf(kept: String, offer: ExtensionOffer, installed: Boolean) = names.allOf(kept).map { name ->
        SourceRow(name, name, offer.title, offer.language, installed)
    }
}
