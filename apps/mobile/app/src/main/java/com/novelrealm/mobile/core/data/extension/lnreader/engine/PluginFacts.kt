package com.novelrealm.mobile.core.data.extension.lnreader.engine

import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.lnreader.declared.DeclaredInput
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What a program answers: a field may be missing, null, or a number where a text is expected. */
internal val pluginJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
}

/**
 * What a program says of itself once it started, kept not to run it again before it is read: the address of its [site],
 * null when it is not a web address, the headers the site wants with its images, its filters and settings by their key,
 * and whether it gives the chapters of a novel page by page.
 */
@Serializable
internal data class PluginFacts(
    val id: String = "",
    val site: String? = null,
    val imageHeaders: Map<String, String> = emptyMap(),
    val filters: Map<String, DeclaredInput> = emptyMap(),
    val settings: Map<String, DeclaredInput> = emptyMap(),
    val hasPages: Boolean = false,
) {
    fun text(): String = pluginJson.encodeToString(serializer(), this)

    companion object {
        /** @throws ExtensionException when [text] is not what a program says of itself */
        fun of(text: String): PluginFacts = try {
            pluginJson.decodeFromString(serializer(), text)
        } catch (error: SerializationException) {
            throw ExtensionException("The extension does not describe itself as LNReader expects", error)
        }
    }
}
