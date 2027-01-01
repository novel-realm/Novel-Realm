package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.text.ChapterBodyReader
import com.novelrealm.mobile.core.data.source.text.ChapterTextRules
import org.jsoup.Jsoup

private val MARKUP = Regex("""<[a-z!/][^>]*>|&(?:#\d+|#x[\da-f]+|[a-z]+);""", RegexOption.IGNORE_CASE)

/** The program already took the chapter out of its page: what it gives is the body, however short. */
private val reader = ChapterBodyReader(ChapterTextRules(bodySelectors = listOf("body"), minimumTextLength = 1))

/**
 * The text of the chapter at [url] in [body], the page a program made of it, read as the page of any other source.
 *
 * @throws ChapterTextException.ImagesOnly when it holds images and no text
 * @throws PageChangedException when it holds neither
 */
internal fun chapterTextOf(body: String, url: String): String {
    if (body.isNotBlank() && !MARKUP.containsMatchIn(body)) return body.trim()

    return try {
        reader.read(Jsoup.parse(body), url)
    } catch (_: ChapterTextException.Missing) {
        throw PageChangedException(url, "the text of the chapter")
    }
}
