package com.novelrealm.mobile.core.data.extension

import com.novelrealm.mobile.core.data.extension.engine.ExtensionEngine
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.extension.engine.ExtensionPlace
import com.novelrealm.mobile.core.data.extension.identity.FormerNames
import com.novelrealm.mobile.core.data.extension.manager.ExtensionDownloads
import com.novelrealm.mobile.core.data.extension.manager.ExtensionFiles
import com.novelrealm.mobile.core.data.extension.manager.ExtensionManager
import com.novelrealm.mobile.core.data.extension.manager.ExtensionTools
import com.novelrealm.mobile.core.data.extension.manager.InstallStep
import com.novelrealm.mobile.core.data.extension.repos.RepositoryFiles
import com.novelrealm.mobile.core.data.extension.repos.RepositoryStore
import com.novelrealm.mobile.core.data.source.SiteStub
import com.novelrealm.mobile.core.data.source.catalogue.NoChaptersException
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.ExtensionSources
import com.novelrealm.mobile.core.data.source.setting.ConfigurableSource
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import okhttp3.OkHttpClient

/** The code of an extension that does not start. */
const val BROKEN_CODE = "broken"

/**
 * An engine of the tests: a list has one extension per line, `id title language version`, whose code is at
 * `https://files.test/<id>`, with `personal` at the end for a server of the reader. It keeps the code as what it knows
 * of an extension, and refuses [BROKEN_CODE]. Every source it gives finds [novels], whatever is searched.
 */
class TestEngine : ExtensionEngine {
    val released = mutableListOf<String>()
    var novels = emptyList<SNovel>()

    /** The settings the sources declare, none by default. */
    var settings = emptyList<SourceSetting>()

    override val format = "test"

    override fun read(list: String): List<ExtensionOffer>? = list.takeUnless { it.startsWith("<") }?.lines()
        ?.filter(String::isNotBlank)?.map { line ->
            val (id, title, language, version) = line.split(' ')

            ExtensionOffer(id, title, language, version, "https://files.test/$id", site = "https://$id.test",
                personal = line.endsWith(" personal"))
        }

    override suspend fun open(offer: ExtensionOffer, code: String): String =
        if (code == BROKEN_CODE) throw ExtensionException("It does not start") else code

    override fun sources(place: ExtensionPlace): List<HttpSource> {
        if (!place.code.isFile) throw ExtensionException("Its file is missing")

        return listOf(
            if (settings.isEmpty()) TestExtensionSource(place) { novels } else ConfigurableTestSource(place, settings))
    }

    override fun release(name: String) {
        released += name
    }
}

/**
 * The source of an extension of the tests, which only finds [novels]: its [code] is the version that runs, and the text
 * of its chapters. As an engine starts a program at its first call, it opens its file when it is asked.
 */
open class TestExtensionSource(private val place: ExtensionPlace, private val novels: () -> List<SNovel>) :
    HttpSource(OkHttpClient()) {
    val code get() = place.code.readText()

    override val key = place.name
    override val name = place.offer.title
    override val lang = place.offer.language
    override val baseUrl = place.offer.site.orEmpty()
    override val supportsLatest = false

    override suspend fun getPopularNovel(page: Int) = NovelsPage(novels(), hasNextPage = false)

    override suspend fun getLatestUpdates(page: Int) = getPopularNovel(page)

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList) = getPopularNovel(page)

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate = throw NoChaptersException(novel.url)

    override suspend fun getChapterText(chapter: SChapter): String = code
}

/** A source of the tests with settings of its own, which it keeps in memory. */
class ConfigurableTestSource(place: ExtensionPlace, private var kept: List<SourceSetting>) :
    TestExtensionSource(place, { emptyList() }), ConfigurableSource {

    override suspend fun settings() = kept

    override suspend fun keep(setting: SourceSetting) {
        kept = kept.map { if (it.key == setting.key) setting else it }
    }
}

/** The extensions of a phone under [folder], which reads the repositories through [site]. */
class PhoneOfExtensions(
    folder: File,
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher,
    site: SiteStub,
    names: FormerNames = FormerNames(),
    clock: () -> Long = { 0 },
) {
    val engine = TestEngine()
    val files = ExtensionFiles(File(folder, "installed"))
    private val tools = ExtensionTools(files, RepositoryFiles(folder), ExtensionDownloads(site.client, dispatcher),
        listOf(engine), names)
    val manager = ExtensionManager(tools, scope, dispatcher)
    val store = RepositoryStore(tools, manager, dispatcher, clock)
    val sources = ExtensionSources(manager, names)

    /** Installs or updates [extensions] and waits for each to be there or to fail. */
    suspend fun install(vararg extensions: String) {
        extensions.forEach(manager::install)
        manager.steps.first { steps -> steps.values.all { it == InstallStep.FAILED } }
    }
}

fun phoneWithoutRepository(
    folder: File,
    scope: CoroutineScope,
    dispatcher: CoroutineDispatcher = Dispatchers.Unconfined,
) = PhoneOfExtensions(folder, scope, dispatcher, SiteStub { null })

/** The sources of a phone without any extension. */
fun noExtensions(folder: File, scope: CoroutineScope): ExtensionSources = phoneWithoutRepository(folder, scope).sources
