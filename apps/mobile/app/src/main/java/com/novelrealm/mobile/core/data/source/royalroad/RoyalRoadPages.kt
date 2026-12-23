package com.novelrealm.mobile.core.data.source.royalroad

import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.text.paragraphsOf
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** The address of a fiction, whatever follows its id: the slug of its title, or a chapter. */
private val FICTION_PATH = Regex("""^/fiction/(\d+)(?:/|$)""")

/** The picture the site shows for a fiction without a cover. */
private const val NO_COVER = "/dist/img/nocover"

/**
 * The genre of a fiction the structured data of its page says is not family-friendly, the one mark of its content
 * the recorded pages carry, as keiyoushi's MangaDex adds the content rating of a manga to its genres.
 */
private const val MATURE = "Mature"

/** The words of the labels of a fiction that give its status, beside those that give its type. */
private val STATUSES = mapOf(
    "ONGOING" to SNovel.Status.ONGOING,
    "COMPLETED" to SNovel.Status.COMPLETED,
    "HIATUS" to SNovel.Status.ON_HIATUS,
    "INACTIVE" to SNovel.Status.ON_HIATUS,
    "DROPPED" to SNovel.Status.CANCELLED,
    "STUB" to SNovel.Status.LICENSED,
)

/** `/fiction/21220` for any address of the fiction or of one of its chapters, or null for another page. */
internal fun fictionPathOf(path: String): String? = FICTION_PATH.find(path)?.let { "/fiction/${it.groupValues[1]}" }

/** The fictions of a list or of the search at [page], and whether its pagination goes further. */
internal fun listingOf(document: Document, page: Int): NovelsPage {
    val novels = document.select("div.fiction-list-item").mapNotNull(::cardOf).distinctBy(SNovel::url)
    val lastPage = document.select("ul.pagination a[data-page]").mapNotNull { it.attr("data-page").toIntOrNull() }
        .maxOrNull() ?: page

    return NovelsPage(novels, hasNextPage = lastPage > page)
}

/** The fiction at [url], read from [document], its page; a page without its title is one the site changed. */
internal fun detailsOf(document: Document, url: String): SNovel {
    val header = document.selectFirst("div.fic-header")
        ?: throw PageChangedException(document.location(), "header of a fiction")
    val title = header.selectFirst("h1")?.text()?.takeIf(String::isNotBlank)
        ?: throw PageChangedException(document.location(), "title of a fiction")
    val info = document.selectFirst("div.fiction-info")

    return SNovel(
        url = url,
        title = title,
        thumbnailUrl = coverOf(header.selectFirst("img.thumbnail")),
        author = header.selectFirst("a[href^='/profile/']")?.text()?.takeIf(String::isNotBlank),
        status = info?.let(::statusOf) ?: SNovel.Status.UNKNOWN,
        description = info?.selectFirst("div.description div.hidden-content")?.let(::descriptionOf),
        genres = genresOf(document, info),
        memo = memoOf(fictionAddressOf(addressOf(document))?.takeIf { fictionPathOf(it) == url }),
        initialized = true,
    )
}

private fun cardOf(item: Element): SNovel? {
    val link = item.selectFirst("h2.fiction-title a[href]") ?: return null
    val address = link.absUrl("href").toHttpUrlOrNull()?.encodedPath ?: link.attr("href")

    return fictionPathOf(address)?.let {
        SNovel(url = it, title = link.text(), thumbnailUrl = coverOf(item.selectFirst("img[data-type=cover]")),
            status = statusOf(item), memo = memoOf(fictionAddressOf(address)))
    }
}

// The site gives a fiction without a cover its own picture, which the app replaces with its placeholder.
private fun coverOf(image: Element?): String? = image?.absUrl("src")?.takeUnless { it.isBlank() || NO_COVER in it }

private fun statusOf(element: Element): SNovel.Status =
    element.select("span.label").firstNotNullOfOrNull { STATUSES[it.text().trim().uppercase()] }
        ?: SNovel.Status.UNKNOWN

private fun genresOf(document: Document, info: Element?): List<String> {
    val tags = info?.select("span.tags a.fiction-tag")?.eachText().orEmpty().map(String::trim)

    return (tags + listOfNotNull(MATURE.takeIf { isFamilyFriendly(document) == false })).distinct()
}

/** What the schema.org data of [document] says of the fiction, `isFamilyFriendly`, or null when it says nothing. */
private fun isFamilyFriendly(document: Document): Boolean? =
    document.select("script[type=application/ld+json]").firstNotNullOfOrNull { script ->
        val data = try {
            Json.parseToJsonElement(script.data()) as? JsonObject
        } catch (_: SerializationException) {
            null
        }

        (data?.get("isFamilyFriendly") as? JsonPrimitive)?.booleanOrNull
    }

private fun descriptionOf(element: Element): String? =
    paragraphsOf(element, stripInvisible = true, promotional = emptyList()).joinToString("\n\n").ifBlank { null }
