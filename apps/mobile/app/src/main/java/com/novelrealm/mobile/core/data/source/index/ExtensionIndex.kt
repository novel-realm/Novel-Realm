package com.novelrealm.mobile.core.data.source.index

import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent
import java.security.MessageDigest
import kotlinx.serialization.Serializable

/** The file names an entry may have: a theme, or a site under its language. */
private val SAFE_PATH = Regex("""^(themes/[a-z0-9-]+|sites/[a-z]{2,3}(-[A-Za-z0-9]+)*/[a-z0-9-]+)\.json$""")

/** The file names a logo may have. */
private val SAFE_ICON_PATH = Regex("""^icons/[a-z0-9-]+\.(png|webp)$""")

/**
 * `extensions/index.json`, shaped by `extensions/schema/index.schema.json`: every theme and site file with its
 * revision and the sha256 of its bytes, and the logo of each site with the sha256 of its own, so that the app
 * downloads only what changed and refuses altered bytes.
 */
@Serializable
data class ExtensionIndex(
    val schema: Int,
    val revision: Int,
    val minAppEngine: Int,
    val userAgentChromeFloor: Int = SiteUserAgent.BUILT_IN_CHROME_FLOOR,
    val themes: List<ExtensionEntry> = emptyList(),
    val sites: List<ExtensionEntry> = emptyList(),
)

/**
 * One file of the index; [path] is relative to the index, in the repository as at its address. A site that is a
 * language variant of another names the other's key as its [identity]: both are one family, under which the sync
 * stores a novel, so that the novels of either site travel between devices as those of one source.
 */
@Serializable
data class ExtensionEntry(
    val key: String,
    val path: String,
    val revision: Int,
    val minAppEngine: Int,
    val sha256: String,
    val name: String? = null,
    val language: String? = null,
    val theme: String? = null,
    val kotlin: String? = null,
    val icon: ExtensionIcon? = null,
    val identity: String? = null,
) {
    /** Whether [path] names a theme or a site file, and nothing outside the folder of the extensions. */
    val hasSafePath: Boolean get() = SAFE_PATH.matches(path)

    val family: String get() = identity ?: key
}

/**
 * The logo of a site, `icons/<brand>.png` of the folder, which the languages of one site share. It is also what a row
 * asks Coil to draw: the sha256 keys the bitmap in the memory cache, and a new logo comes with a new key.
 */
@Serializable
data class ExtensionIcon(val path: String, val sha256: String) : SiteIcon {
    /** Whether [path] names a logo of `icons/`, and nothing outside the folder of the extensions. */
    val hasSafePath: Boolean get() = SAFE_ICON_PATH.matches(path)
}

/** The sha256 of [bytes] in lower-case hexadecimal, as the index writes it. */
fun sha256Hex(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()
