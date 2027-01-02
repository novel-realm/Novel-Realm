package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.extension.lnreader.declared.PluginSettings
import com.novelrealm.mobile.core.data.extension.lnreader.declared.chosenOf
import com.novelrealm.mobile.core.data.extension.lnreader.declared.filterListOf
import com.novelrealm.mobile.core.data.extension.lnreader.engine.PluginFacts
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginCall
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginProgram
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginRunner
import com.novelrealm.mobile.core.data.source.filter.FilterList
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.novel.SNovelUpdate
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.setting.ConfigurableSource
import com.novelrealm.mobile.core.data.source.setting.SourceSetting
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import okhttp3.Headers
import okhttp3.OkHttpClient

/** The site an extension of LNReader reads: each call runs a function of its [program], as LNReader calls it. */
internal open class PluginSource(
    offer: ExtensionOffer,
    private val facts: PluginFacts,
    private val program: PluginProgram,
    private val runner: PluginRunner,
    network: OkHttpClient,
) : HttpSource(network) {

    override val key = program.name
    override val name = offer.title
    override val lang = offer.language
    override val supportsLatest = true
    override val baseUrl: String get() = getHomeUrl().trimEnd('/')

    private val books = PluginBooks(program, runner, facts.hasPages)
    private val lists = PluginLists(program, runner)

    override fun headersBuilder(): Headers.Builder =
        Headers.Builder().apply { facts.imageHeaders.forEach { (name, value) -> set(name, value) } }

    override suspend fun getFilterList(): FilterList = filterListOf(facts.filters)

    override suspend fun getPopularNovel(page: Int): NovelsPage = lists.open(PluginCall("popular", page = page))

    override suspend fun getLatestUpdates(page: Int): NovelsPage = lists.open(PluginCall("latest", page = page))

    override suspend fun getSearchNovel(page: Int, query: String, filters: FilterList): NovelsPage =
        if (query.isBlank()) lists.open(PluginCall("popular", page = page, filters = chosenOf(filters)))
        else lists.open(PluginCall("search", query, page))

    override suspend fun getNovelUpdate(
        novel: SNovel,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SNovelUpdate {
        val part = when {
            fetchDetails && fetchChapters -> BookPart.BOTH
            fetchDetails -> BookPart.DETAILS
            fetchChapters -> BookPart.CHAPTERS
            else -> return SNovelUpdate(novel, chapters)
        }

        val book = books.open(novel, part)

        return SNovelUpdate(if (fetchDetails) book.details(novel) else novel) {
            if (fetchChapters) books.pages(book).toList().flatten().distinctBy(SChapter::url) else chapters
        }
    }

    override fun getChapterPages(novel: SNovel): Flow<List<SChapter>> =
        flow { emitAll(books.pages(books.open(novel, BookPart.CHAPTERS))) }

    override suspend fun getChapterText(chapter: SChapter): String = try {
        chapterTextOf(runner.run(program, PluginCall("chapter", chapter.url)).data, getChapterUrl(chapter))
    } catch (error: IOException) {
        throw chapterFailure(chapter, getChapterUrl(chapter), error)
    } catch (error: ExtensionException) {
        throw chapterFailure(chapter, getChapterUrl(chapter), error)
    }

    /** That of a server of the reader is the one its program gave at its last run. */
    override fun getHomeUrl(): String = facts.site ?: program.storage.site.orEmpty()

    override fun getNovelUrl(novel: SNovel): String = addressOf(getHomeUrl(), novel.url, novel.memo)

    override fun getChapterUrl(chapter: SChapter): String = addressOf(getHomeUrl(), chapter.url, chapter.memo)
}

/** A [PluginSource] whose program declares settings, which it reads from what it keeps. */
internal class SetPluginSource(
    offer: ExtensionOffer,
    facts: PluginFacts,
    private val program: PluginProgram,
    private val runner: PluginRunner,
    network: OkHttpClient,
) : PluginSource(offer, facts, program, runner, network), ConfigurableSource {

    private val settings = PluginSettings(facts.settings, program.storage)

    override suspend fun settings(): List<SourceSetting> = settings.all()

    // A program often reads its settings once, as it starts.
    override suspend fun keep(setting: SourceSetting) {
        settings.keep(setting)
        runner.close(program)
    }
}
