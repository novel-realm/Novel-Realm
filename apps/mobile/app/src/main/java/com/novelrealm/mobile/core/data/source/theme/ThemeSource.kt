package com.novelrealm.mobile.core.data.source.theme

import com.novelrealm.mobile.core.data.source.behaviour.NetworkRules
import com.novelrealm.mobile.core.data.source.behaviour.applyNetworkRules
import com.novelrealm.mobile.core.data.source.behaviour.hostBudgets
import com.novelrealm.mobile.core.data.source.behaviour.isLocked
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.filter.ThemeFilterOptions
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.online.asJsoup
import com.novelrealm.mobile.core.data.source.text.ChapterBodyReader
import com.novelrealm.mobile.core.data.source.text.ChapterTextRules
import com.novelrealm.mobile.core.sitenetwork.ratelimit.RateLimit
import kotlinx.serialization.KSerializer
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document

/** What the settings of every theme give: the network rules of the site and where the text of a chapter is. */
interface ThemeRules {
    val network: NetworkRules
    val content: ChapterTextRules
}

/**
 * The base of the engines of the themes, in the shape of keiyoushi's multisrc themes such as MangaThemesia: the
 * settings of the theme with those of the site, decoded with [serializer], the network rules they give, the novel an
 * address opens and the text of a chapter. An engine is an open class whose hooks are protected and open, so that the
 * Kotlin class a site file names beside its theme extends it and overrides only what its site does differently, the
 * values of its site staying data in its file.
 */
abstract class ThemeSource<S : ThemeRules>(
    themeSettings: ThemeSettings,
    network: OkHttpClient,
    filterCache: FilterDataCache,
    serializer: KSerializer<S>,
) : KeiSource(themeSettings.site, network, filterCache) {

    /** The settings of the theme with the overrides of the site. */
    protected val settings: S = themeSettings.decode(serializer)

    /** The words the theme reads in the pages of the site. */
    protected val vocabulary: ThemeVocabulary = themeSettings.vocabulary

    /** The options of the filters of the theme and the site. */
    protected val filterOptions: ThemeFilterOptions = themeSettings.filters

    private val bodyReader = ChapterBodyReader(settings.content)

    override val hostBudgets: List<RateLimit> get() = settings.network.hostBudgets()

    override fun OkHttpClient.Builder.configureClient(): OkHttpClient.Builder =
        applyNetworkRules(settings.network, baseUrl)

    override fun Headers.Builder.configureHeaders(): Headers.Builder = applyNetworkRules(settings.network)

    override suspend fun getNovelByUrl(url: HttpUrl): SNovel? = novelPageAt(url)?.let(::novelDetailsParse)

    override suspend fun getChapterText(chapter: SChapter): String {
        val url = getChapterUrl(chapter)

        if (chapter.isLocked) throw ChapterTextException.Locked(url)

        return chapterTextParse(chapterPageAt(url), url)
    }

    /** The page of the novel [url] leads to, an address of the site, or null when it leads to none. */
    protected abstract suspend fun novelPageAt(url: HttpUrl): Document?

    /** The novel of [document], its page. */
    protected abstract fun novelDetailsParse(document: Document): SNovel

    /** The page of the chapter at [url]. */
    protected open suspend fun chapterPageAt(url: String): Document = client.get(url, headers).asJsoup()

    /** The text of the chapter at [url] in [document], its page, where the `content` of the settings says. */
    protected open fun chapterTextParse(document: Document, url: String): String = bodyReader.read(document, url)
}
