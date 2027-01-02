package com.novelrealm.mobile.core.data.source.siteicon

import coil3.map.Mapper
import coil3.request.Options

/**
 * Hands the logo of an extension to Coil as its address, loaded and kept on the disk as any other image; as the files
 * of the extensions, one in plain http is not loaded.
 */
class LinkedIconMapper : Mapper<LinkedIcon, String> {

    override fun map(data: LinkedIcon, options: Options): String? =
        data.url.takeIf { it.startsWith("https://", ignoreCase = true) }
}
