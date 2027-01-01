package com.novelrealm.mobile.core.data.extension.lnreader.longpage

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import org.jsoup.Jsoup

/**
 * Lets jsoup read the long pages in place of the parser of cheerio, which takes more than a second on the longest ones:
 * `long-pages.js` then hands cheerio the same tree, and nothing else changes. Without this line of `PluginSession`,
 * cheerio reads every page itself.
 */
internal fun QuickJs.bindLongPages() {
    function("__readPage") { args -> pageTree(args.first().toString()) }
}

internal const val NOSCRIPT = "noscript"

/** The tag that stands for `noscript` while jsoup reads a page: `long-pages.js` leaves to cheerio those that say it. */
internal const val STAND_IN = "noframes"

private val NOSCRIPT_TAG = Regex("""(</?)$NOSCRIPT(?=[\s/>])""", RegexOption.IGNORE_CASE)

/**
 * The tree of the page [html]. The standard ends every line the same way before it reads a page. With scripts on, as
 * cheerio has them, the inside of a noscript is one raw text, where jsoup reads elements: the other tag of the standard
 * with that rule takes its place.
 */
internal fun pageTree(html: String): String {
    val text = html.replace("\r\n", "\n").replace('\r', '\n')

    return PageTree().write(Jsoup.parse(NOSCRIPT_TAG.replace(text, "$1$STAND_IN")))
}
