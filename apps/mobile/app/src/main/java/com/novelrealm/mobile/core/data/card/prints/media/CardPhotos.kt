package com.novelrealm.mobile.core.data.card.prints.media

import android.net.Uri
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.core.data.card.store.files.CARD_KEY
import com.novelrealm.mobile.core.data.card.store.files.CardDisk
import com.novelrealm.mobile.core.data.card.store.files.atomicWrite
import com.novelrealm.mobile.core.network.resolveImageUrl
import java.io.File
import java.util.UUID

internal class CardPhotos(private val disk: CardDisk, private val media: CardMediaRepository) {
    suspend fun pick(uri: Uri): String? {
        val key = UUID.randomUUID().toString()

        return copy(key, uri)?.let { key }
    }

    suspend fun get(key: String): File? {
        val cached = disk.access { photo(key).takeIf(File::isFile) ?: original(key) }

        if (cached != null || CARD_KEY.matches(key)) return cached

        val url = resolveImageUrl(key)?.takeIf { it.startsWith(BuildConfig.BASE_URL.trimEnd('/') + "/") }

        return url?.let { copy(key, it) }
    }

    suspend fun jpeg(key: String): File? {
        val source = get(key) ?: return null

        return if (source.extension == "jpg") source else copy(key, source)
    }

    private suspend fun copy(key: String, source: Any): File? {
        val picture = if (disk.active) media.image(source) else null

        if (picture == null) return null

        return disk.access {
            photo(key).also { target ->
                if (!target.exists()) target.atomicWrite(picture::writeJpeg)
            }
        }
    }
}
