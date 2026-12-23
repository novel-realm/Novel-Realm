// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from keiyoushi/extensions-source at f8ef75b4, core/src/main/kotlin/keiyoushi/utils/Jsoup.kt, and from
// mihonapp/mihon at 6770b88, source-api/src/main/kotlin/eu/kanade/tachiyomi/util/JsoupExtensions.kt (selectText,
// attrOrText).
// Modified for Novel Realm: one file for both, keiyoushi's asJsoup, which closes the answer, in place of Mihon's, and
// paragraphsText, the text in paragraphs the engines of the themes share as keiyoushi's share Element.toMarkdown.
package com.novelrealm.mobile.core.data.source.online

import com.novelrealm.mobile.core.sitenetwork.sites.BrowserCheckException
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.jsoup.select.Elements

/** The script of the check of Anubis, a proof of work a browser solves on its own. */
private const val ANUBIS_CHECK = "script#anubis_challenge"

/**
 * Parses the body of this answer as HTML, its links resolved against its address, then closes it. Anubis answers 200
 * with its check in place of the page, which the WebView passes and the app does not: it fails as such.
 */
fun Response.asJsoup(): Document = use { response ->
    val address = response.request.url.toString()
    val document = Jsoup.parse(response.body.byteStream(), null, address)

    if (document.selectFirst(ANUBIS_CHECK) != null) throw BrowserCheckException(address)

    document
}

/** As [asJsoup], with [parser], such as [Parser.xmlParser]. */
fun Response.asJsoup(parser: Parser): Document = use { response ->
    Jsoup.parse(response.body.byteStream(), null, response.request.url.toString(), parser)
}

/** Parses this HTML, its links resolved against [baseUrl]. */
fun String.asJsoup(baseUrl: String): Document = Jsoup.parse(this, baseUrl)

/** The value of [attributeKey] trimmed, or null when the attribute is missing or blank. */
fun Element.attrOrNull(attributeKey: String): String? = attr(attributeKey).takeUnless { it.isBlank() }?.trim()

fun Element.selectLast(cssQuery: String): Element? = select(cssQuery).lastOrNull()

fun Element.textOrNull(): String? = text().takeUnless { it.isEmpty() }

fun Elements.textOrNull(): String? = text().takeUnless { it.isEmpty() }

/** The text of this element alone, without that of its children, or null when it is empty. */
fun Element.ownTextOrNull(): String? = ownText().takeUnless { it.isEmpty() }

/** The text of the first element matching [css], or [defaultValue] when none does. */
fun Element.selectText(css: String, defaultValue: String? = null): String? = select(css).first()?.text() ?: defaultValue

/** The attribute [css] of this element, or its text when [css] is `text`. */
fun Element.attrOrText(css: String): String = if (css != "text") attr(css) else text()

/** The text of this element in paragraphs, such as a synopsis: that of its `p` elements, or its own without any. */
fun Element.paragraphsText(): String? = select("p").ifEmpty { listOf(this) }
    .map(Element::text)
    .filter(String::isNotBlank)
    .joinToString("\n\n")
    .ifBlank { null }
