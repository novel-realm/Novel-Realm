package com.novelrealm.mobile.core.data.extension.lnreader.listing

import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val json = Json { ignoreUnknownKeys = true }

/**
 * An extension as a list of LNReader has it. Two more fields, `customJS` and `customCSS`, dress the page LNReader shows
 * a chapter in: this app reads a text, not a page, and has no use for them.
 */
@Serializable
private data class ListedPlugin(
    val id: String,
    val name: String,
    val site: String,
    val lang: String,
    val version: String,
    val url: String,
    val iconUrl: String? = null,
)

/** The extensions of [list], a `plugins.min.json` of LNReader; null when it is a list of another shape. */
internal fun pluginOffers(list: String): List<ExtensionOffer>? =
    entriesOf(list)?.mapNotNull(::offerOf)?.takeIf { it.isNotEmpty() }

private fun entriesOf(list: String): JsonArray? = try {
    json.parseToJsonElement(list) as? JsonArray
} catch (_: SerializationException) {
    null
}

// One entry that lacks a field does not hide the others.
private fun offerOf(entry: JsonElement): ExtensionOffer? = try {
    val plugin = json.decodeFromJsonElement<ListedPlugin>(entry)
    val site = plugin.site.takeIf { it.toHttpUrlOrNull() != null }

    ExtensionOffer(plugin.id, plugin.name, languageCode(plugin.lang), plugin.version, plugin.url, plugin.iconUrl, site,
        personal = site == null)
} catch (_: IllegalArgumentException) {
    null
}
