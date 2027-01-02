package com.novelrealm.mobile.core.data.extension.lnreader.source

import com.novelrealm.mobile.core.data.source.novel.EMPTY_MEMO
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.novel.SNovel
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

private const val PAGE = "page"

/**
 * A novel as `calls.js` gives it, with its chapters when they were asked for. [path] is what its program knows it by,
 * kept as it is, and [page] its address on the site when it is not that path after the address of the site.
 */
@Serializable
internal data class PluginNovel(
    val name: String = "",
    val path: String = "",
    val page: String? = null,
    val cover: String? = null,
    val summary: String? = null,
    val artist: String? = null,
    val author: String? = null,
    val genres: String = "",
    val status: String = "",
    val totalPages: Int = 0,
    val chapters: List<PluginChapter> = emptyList(),
) {
    fun row() = SNovel(
        url = path,
        title = name.trim(),
        thumbnailUrl = cover?.trim()?.takeIf(String::isNotEmpty),
        artist = artist,
        author = author,
        status = statusOf(status),
        description = summary,
        genres = genres.split(',').map(String::trim).filter(String::isNotEmpty).distinct(),
        memo = memoOf(page),
    )

    /** The details of [novel], under the title it has when the program gives none. */
    fun details(novel: SNovel): SNovel =
        row().copy(url = novel.url, title = name.trim().ifEmpty { novel.title }, initialized = true)
}

@Serializable
internal data class PluginChapter(
    val name: String = "",
    val path: String = "",
    val page: String? = null,
    val date: Long = 0,
    val number: Float = -1f,
    val scanlators: List<String> = emptyList(),
) {
    // Some sites leave a chapter without a title: the end of its address says at least which one it is.
    fun row() = SChapter(path, name.ifBlank { path.trim('/').substringAfterLast('/') }, number,
        scanlators.filter(String::isNotBlank), date, memoOf(page))
}

/** The page of [path] on the site at [home], as LNReader works it out in src/services/plugin/fetch.ts. */
internal fun addressOf(home: String, path: String, memo: JsonObject): String = when {
    path.startsWith("//") -> "https:$path"
    "://" in path.substringBefore('?') -> path
    else -> pageOf(memo) ?: (home + path)
}

/** The address of a page a program works out from a path, kept with the row since a program only runs to be read. */
private fun pageOf(memo: JsonObject): String? = memo[PAGE]?.jsonPrimitive?.contentOrNull

private fun memoOf(page: String?): JsonObject = page?.let { JsonObject(mapOf(PAGE to JsonPrimitive(it))) } ?: EMPTY_MEMO

/** The status LNReader calls [name], `Publishing Finished` say; its last two, which only it has, tell nothing here. */
private fun statusOf(name: String): SNovel.Status {
    val constant = name.uppercase().replace(' ', '_')

    return SNovel.Status.entries.find { it.name == constant } ?: SNovel.Status.UNKNOWN
}
