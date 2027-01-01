package com.novelrealm.mobile.core.data.extension.repos

import com.novelrealm.mobile.core.data.extension.identity.repositoryKeyOf
import com.novelrealm.mobile.core.data.extension.identity.repositoryPageOf
import com.novelrealm.mobile.core.data.extension.identity.repositoryTitleOf
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** The repositories the app names itself, by their key. */
private val TITLES = mapOf("lnreader" to "LNReader")

/**
 * A repository the member added, Mihon's extension store: the [link] of its list, the [key] that begins the name of its
 * sources, the [title] the screens show, and the [format] that says which engine runs its extensions.
 */
@Serializable
data class ExtensionRepository(
    val key: String,
    val link: String,
    val title: String,
    val format: String,
    internal val alternateList: Boolean = false,
) {
    /** The page of the repository in a browser. */
    val page: String get() = repositoryPageOf(link.toHttpUrl())
}

internal fun repositoryAt(link: HttpUrl, format: String): ExtensionRepository {
    val key = repositoryKeyOf(link)

    return ExtensionRepository(key, link.toString(), TITLES[key] ?: repositoryTitleOf(link), format)
}
