package com.novelrealm.mobile.core.data.source.archiveofourown

import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.novel.NovelsPage
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import com.novelrealm.mobile.core.data.source.text.paragraphsOf
import com.novelrealm.mobile.core.data.source.theme.tryParseDate
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/** The path of a work wherever it sits in an address: on its own, after a collection, before a chapter. */
private val WORK_PATH = Regex("""(?:^|/)works/(\d+)""")

/** What follows the author in the heading of a blurb when the work is a gift: `for` and its recipients. */
private val GIFT = Regex("""\s+for\b.*$""")

/** The chapters of a work as the site counts them: `3/12`, or `3/?` while its author has not said how many. */
private val CHAPTER_COUNT = Regex("""^([\d,]+)/([\d,]+|\?)$""")

/** In the order of the page of a work: the fandoms first, as the site is browsed by fandom. */
private val TAG_KINDS = listOf("fandom", "rating", "warning", "category", "relationship", "character", "freeform")

private val INDEX_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

internal fun workPathOf(url: String): String? =
    (url.toHttpUrlOrNull()?.encodedPath ?: url).let(WORK_PATH::find)?.let { "/works/${it.groupValues[1]}" }

/**
 * The works of a page of the search. The site answers a search it cannot run, such as one with an unbalanced quote,
 * with HTTP 200, no work and its reason above them, which fails as a [SiteException] rather than an empty page.
 */
internal fun worksOf(document: Document): NovelsPage {
    val works = document.select("li.work.blurb").mapNotNull(::blurbOf).distinctBy(SNovel::url)
    val refusal = document.selectFirst("#main .flash.error")?.text()?.trim().orEmpty()

    if (works.isEmpty() && refusal.isNotEmpty()) throw SiteException(document.location(), refusal)

    return NovelsPage(works, hasNextPage = document.selectFirst("ol.pagination a[rel=next]") != null)
}

/** [document] is the page of the work, or that of its first chapter when it has several. */
internal fun workOf(document: Document, url: String): SNovel {
    val preface = document.selectFirst("#workskin > .preface") ?: document.selectFirst(".preface")
    val title = preface?.selectFirst("h2.title")?.text()?.trim()
    val meta = document.selectFirst("dl.work.meta")

    if (preface == null || title.isNullOrEmpty()) throw PageChangedException(document.location(), "work title")

    return SNovel(
        url = url,
        title = title,
        author = preface.selectFirst("h3.byline")?.let { byline -> authorsOf(byline, byline.text()) },
        status = meta?.selectFirst("dd.chapters")?.text()?.let(::statusOfCount) ?: SNovel.Status.UNKNOWN,
        description = preface.selectFirst("div.summary blockquote.userstuff")?.let(::summaryOf),
        genres = meta?.let { TAG_KINDS.flatMap { kind -> it.select("dd.$kind.tags a.tag").eachText() } }.orEmpty()
            .distinct(),
        initialized = true,
    )
}

/**
 * An index there without a row, the case of some one-shots, gives the work itself as its one chapter. A row that does
 * not read fails the list, rather than leaving a chapter out of it.
 */
internal fun chaptersOf(document: Document, work: String): List<SChapter> {
    val index = document.selectFirst("ol.chapter.index")
    val rows = index?.select("> li").orEmpty()
    val chapters = rows.mapIndexedNotNull { position, row -> chapterOf(row, number = position + 1) }
    val title = document.selectFirst("h2.heading a[href]")?.text()?.trim()?.takeIf(String::isNotEmpty)

    return when {
        rows.isNotEmpty() && chapters.size == rows.size -> chapters.reversed()
        index?.childrenSize() == 0 && title != null -> listOf(SChapter(url = work, name = title, chapterNumber = 1f))
        else -> throw PageChangedException(document.location(), "chapter index")
    }
}

private fun blurbOf(blurb: Element): SNovel? {
    val heading = blurb.selectFirst("h4.heading")
    val link = heading?.select("a[href]")?.firstOrNull { workPathOf(it.attr("href")) != null }
    val path = link?.let { workPathOf(it.attr("href")) }
    val title = link?.text()?.trim().orEmpty()

    return if (heading == null || path == null || title.isEmpty()) {
        null
    } else {
        SNovel(
            url = path,
            title = title,
            author = authorsOf(heading, heading.ownText().substringAfter("by ", "").replace(GIFT, "")),
            status = blurb.selectFirst("span.iswip")?.let(::statusOfMark) ?: SNovel.Status.UNKNOWN,
            description = blurb.selectFirst("blockquote.summary")?.let(::summaryOf),
            genres = blurb.select("h5.fandoms a.tag, ul.tags a.tag").eachText().distinct(),
        )
    }
}

private fun chapterOf(row: Element, number: Int): SChapter? {
    val link = row.selectFirst("a[href]")
    val path = link?.absUrl("href")?.toHttpUrlOrNull()?.encodedPath
    val posted = row.selectFirst("span.datetime")?.text()?.trim('(', ')', ' ')

    return if (link == null || path == null) {
        null
    } else {
        SChapter(
            url = path,
            name = link.text().trim(),
            chapterNumber = number.toFloat(),
            dateUpload = INDEX_DATE.tryParseDate(posted, ZoneOffset.UTC),
        )
    }
}

// A work posted anonymously links no author: its heading or byline only says so in its text.
private fun authorsOf(names: Element, unlinked: String): String? =
    names.select("a[rel=author]").eachText().ifEmpty { listOf(unlinked.trim()) }
        .filter(String::isNotEmpty)
        .joinToString(", ")
        .ifEmpty { null }

private fun statusOfMark(mark: Element): SNovel.Status = when {
    mark.hasClass("complete-yes") -> SNovel.Status.COMPLETED
    mark.hasClass("complete-no") -> SNovel.Status.ONGOING
    else -> SNovel.Status.UNKNOWN
}

private fun statusOfCount(count: String): SNovel.Status {
    val (posted, planned) = CHAPTER_COUNT.find(count.trim())?.destructured ?: return SNovel.Status.UNKNOWN

    return if (posted == planned) SNovel.Status.COMPLETED else SNovel.Status.ONGOING
}

private fun summaryOf(summary: Element): String? =
    paragraphsOf(summary, stripInvisible = true, promotional = emptyList()).joinToString("\n\n").ifEmpty { null }
