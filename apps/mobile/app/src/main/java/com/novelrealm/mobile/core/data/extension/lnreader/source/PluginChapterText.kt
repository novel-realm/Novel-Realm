package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.lnreader.program.ProgramException
import com.novelrealm.mobile.core.data.source.catalogue.ChapterTextException
import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.text.ChapterBodyReader
import com.novelrealm.mobile.core.data.source.text.ChapterTextRules
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_PAYMENT_REQUIRED
import java.net.HttpURLConnection.HTTP_UNAUTHORIZED
import org.jsoup.Jsoup

private val MARKUP = Regex("""<[a-z!/][^>]*>|&(?:#\d+|#x[\da-f]+|[a-z]+);""", RegexOption.IGNORE_CASE)

/** What the programs of LNReader write in the name of a chapter its site locks. */
private const val PADLOCK = "🔒"

/** The codes of a site that keeps a page for those who signed in or paid. */
private val WITHHELD = setOf(HTTP_UNAUTHORIZED, HTTP_PAYMENT_REQUIRED, HTTP_FORBIDDEN)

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

/**
 * Why [chapter], at [url], has no text after [failure]. One its program lists with a padlock is locked when the site
 * answered without the text. A site out of reach or its check keeps its own reason, and so does any other chapter.
 */
internal fun chapterFailure(chapter: SChapter, url: String, failure: Exception): Exception {
    val isWithheld = when (failure) {
        is PageChangedException -> true
        is HttpException -> failure.code in WITHHELD
        is ExtensionException -> failure.cause is ProgramException
        else -> false
    }

    return if (isWithheld && PADLOCK in chapter.name) ChapterTextException.Locked(url) else failure
}
