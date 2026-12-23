package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.source.archiveofourown.ArchiveOfOurOwnSource
import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.chikari.ChikariSource
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.definition.ThemeDefinition
import com.novelrealm.mobile.core.data.source.novelfrance.NovelFranceSource
import com.novelrealm.mobile.core.data.source.royalroad.RoyalRoadSource
import com.novelrealm.mobile.core.data.source.readnovelfull.NovelBinSource
import com.novelrealm.mobile.core.data.source.theme.FilterDataCache
import com.novelrealm.mobile.core.data.source.theme.KeiSource
import com.novelrealm.mobile.core.data.source.theme.ThemeSettings
import com.novelrealm.mobile.core.data.source.wattpad.WattpadSource
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient

/** The source classes of the app, by the name a site file gives in `kotlin`. */
private val KOTLIN_SOURCES: Map<String, (SiteDefinition, OkHttpClient, FilterDataCache) -> CatalogueSource> = mapOf(
    "Chikari" to ::ChikariSource,
    "Wattpad" to ::WattpadSource,
    "ArchiveOfOurOwn" to ::ArchiveOfOurOwnSource,
    "RoyalRoad" to ::RoyalRoadSource,
    "NovelBin" to ::NovelBinSource,
    "NovelFrance" to ::NovelFranceSource,
)

/** What builds the source of one site, its class or the engine of its theme already chosen. */
private typealias SiteBuilder = (OkHttpClient, FilterDataCache) -> CatalogueSource

/** Whether this build has the class [site] names, or the engine of its [theme], the one the site follows. */
internal fun readsSite(site: SiteDefinition, theme: ThemeDefinition?): Boolean =
    builderOf(site, theme, THEMED_SOURCES) != null

private fun builderOf(
    site: SiteDefinition,
    theme: ThemeDefinition?,
    themedSources: Map<String, ThemedSource>,
): SiteBuilder? {
    val kotlin = site.kotlin?.let(KOTLIN_SOURCES::get)
    val engine = theme?.let { engineOf(site, it, themedSources) }

    return when {
        kotlin != null -> { network, cache -> kotlin(site, network, cache) }
        theme != null && engine != null -> { network, cache -> engine(ThemeSettings(theme, site), network, cache) }
        else -> null
    }
}

// A class named beside a theme is a subclass of the engine of that theme, or no source of this build.
private fun engineOf(
    site: SiteDefinition,
    theme: ThemeDefinition,
    themedSources: Map<String, ThemedSource>,
): ThemeEngine? {
    val themed = site.kotlin?.let(themedSources::get)

    return when {
        site.kotlin == null -> THEME_ENGINES[theme.engine.kind]
        themed != null && themed.engine == theme.engine.kind -> themed.build
        else -> null
    }
}

/**
 * Builds the source of a site file with [network], the client of the sites, its filter data kept under
 * [filterDirectory] and fetched in [scope]: the class the site names, the subclass of the engine of its theme it names
 * among [themedSources], or else the engine of its theme. A site whose theme is missing, has no engine in this build,
 * names a class this build lacks, or whose settings do not read has no source, and neither has a site whose source
 * fails to build, such as a language its class does not know: a bad value of a file never takes the app down,
 * [failures] hears of it. The budgets a source declares for its hosts go to [budgets], the registry of the hosts every
 * client of the sites shares.
 */
class SourceFactory(
    private val network: OkHttpClient,
    private val filterDirectory: File,
    private val scope: CoroutineScope,
    private val budgets: (host: String, budget: RateLimit) -> Unit = { _, _ -> },
    private val themedSources: Map<String, ThemedSource> = THEMED_SOURCES,
    private val failures: (site: SiteDefinition, cause: Throwable) -> Unit = { _, _ -> },
) {
    /** The source of [site], its theme among [themes], or null when it has none. */
    fun create(site: SiteDefinition, themes: List<ThemeDefinition>): CatalogueSource? {
        val built = runCatching { build(site, themes).also { (it as? KeiSource)?.let(::register) } }
        val failure = built.exceptionOrNull()

        if (failure is CancellationException) throw failure

        failure?.let { failures(site, it) }

        return built.getOrNull()
    }

    private fun build(site: SiteDefinition, themes: List<ThemeDefinition>): CatalogueSource {
        val theme = site.theme?.let { key -> themes.firstOrNull { it.key == key } }
        val builder = checkNotNull(builderOf(site, theme, themedSources)) { "No class or engine of this build" }

        return builder(network, filterCache(site))
    }

    private fun register(source: KeiSource) {
        val declared = source.hostBudgets

        source.hosts.forEach { host -> declared.forEach { budgets(host, it) } }
    }

    private fun filterCache(site: SiteDefinition) = FilterDataCache(File(filterDirectory, "${site.key}.json"), scope)
}
