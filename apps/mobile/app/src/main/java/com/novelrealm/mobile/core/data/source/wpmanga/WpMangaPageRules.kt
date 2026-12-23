// Copyright 2015 Javier Tomás
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from keiyoushi/extensions-source at f8ef75b4,
// lib-multisrc/madara/src/eu/kanade/tachiyomi/multisrc/madara/MadaraBase.kt: getPageList and fetchChapterDocument.
// Modified for Novel Realm: the page of a text chapter rather than its images, and the behaviours of the reader read
// from the theme and site files.
package com.novelrealm.mobile.core.data.source.wpmanga

import com.novelrealm.mobile.core.data.source.catalogue.PageChangedException
import com.novelrealm.mobile.core.data.source.http.get
import com.novelrealm.mobile.core.data.source.online.asJsoup
import kotlinx.serialization.Serializable
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import org.jsoup.nodes.Document

/**
 * What the reader of WP Manga does to a chapter page, `chapterPage` in a theme or site file: [protector] decrypts the
 * chapter of its protector, and [singlePagerToList] asks again for a chapter split across pages as one, and refuses it
 * when the site still answers one page of it.
 */
@Serializable
data class WpMangaPageRules(val protector: Boolean = true, val singlePagerToList: Boolean = true)

/** The page of the chapter at [chapterUrl], whole and decrypted as [rules] say. */
suspend fun OkHttpClient.chapterPage(chapterUrl: String, headers: Headers, rules: WpMangaPageRules): Document {
    val first = get(chapterUrl, headers).asJsoup()
    val document = if (rules.singlePagerToList && first.isSplit()) {
        get(chapterUrl.toHttpUrl().newBuilder().addQueryParameter("style", "list").build(), headers).asJsoup()
            .also { if (it.isSplit()) throw PageChangedException(chapterUrl, "whole chapter") }
    } else {
        first
    }

    return if (rules.protector) unprotected(document) else document
}

/** Whether this page of a chapter is one of several, which the pager of WP Manga leads through. */
private fun Document.isSplit(): Boolean = selectFirst("#single-pager") != null
