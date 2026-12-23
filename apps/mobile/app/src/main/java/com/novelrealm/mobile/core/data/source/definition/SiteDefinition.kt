package com.novelrealm.mobile.core.data.source.definition

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

private val NOTHING = JsonObject(emptyMap())

/**
 * A site file of `extensions/sites/<language>/<key>.json`, shaped by `extensions/schema/site.schema.json`: the site,
 * then what it changes in its [theme], or the [kotlin] class of the app that reads it. [overrides], [vocabulary] and
 * [filters] stay JSON here: the engine of a theme merges them onto the theme defaults. [icon] is the path of its logo,
 * which the index lists with its sha256, and [coverHosts] the hosts that serve its covers alone, such as a CDN.
 */
@Serializable
data class SiteDefinition(
    val schema: Int,
    val revision: Int,
    val minAppEngine: Int,
    val key: String,
    val name: String,
    val language: String,
    val baseUrl: String,
    val theme: String? = null,
    val kotlin: String? = null,
    val mirrors: List<String> = emptyList(),
    val coverHosts: List<String> = emptyList(),
    val contentRating: ContentRating = ContentRating.SAFE,
    val contentKind: ContentKind = ContentKind.NOVEL,
    val overrides: JsonObject = NOTHING,
    val vocabulary: JsonObject = NOTHING,
    val filters: JsonObject = NOTHING,
    val notes: String? = null,
    val icon: String? = null,
)

/** Whether a site holds adult novels: none, some, or only those. */
@Serializable
enum class ContentRating {
    @SerialName("safe")
    SAFE,

    @SerialName("mixed")
    MIXED,

    @SerialName("adult")
    ADULT,
}

@Serializable
enum class ContentKind {
    @SerialName("novel")
    NOVEL,

    @SerialName("manga")
    MANGA,

    @SerialName("both")
    BOTH,
}
