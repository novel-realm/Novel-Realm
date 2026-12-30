package com.novelrealm.mobile.core.data.card.store.files

import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.chaptercache.TEMP_INFIX
import java.io.File

/** Old files can still belong to unsent messages and posts, even when the card now has another picture. */
internal fun CardFiles.sweep(before: Long, waiting: List<CardPrint>) {
    val assets = listOf(images, photos, cache)
    val records = listOf(cards, drafts)
    val temporary = ".$TEMP_INFIX"

    for (folder in records + assets + root) {
        folder.listFiles().orEmpty().filter { temporary in it.name && it.lastModified() < before }.forEach(File::delete)
    }

    val kept = mutableSetOf<File>()
    waiting.forEach { protect(it.local, it.photo, kept) }

    if (archive.exists() || File(root, "cards.json.bad").exists() || !protectRecords(kept)) return

    for (folder in assets) {
        folder.listFiles().orEmpty().filter { it.lastModified() < before && it !in kept }.forEach(File::delete)
    }
}

// An unreadable record can be from a later release. Leave its pictures for that release too.
private fun CardFiles.protectRecords(kept: MutableSet<File>) = listOf(cards, drafts).all { folder ->
    !folder.exists() || folder.listFiles()?.all { file ->
        file.extension == "json" && protectRecord(folder, file.nameWithoutExtension, kept)
    } == true
}

private fun CardFiles.protectRecord(folder: File, key: String, kept: MutableSet<File>): Boolean {
    val record = if (folder == cards) saved(key)?.print?.let { protect(it.local, it.photo, kept) }
        else pending(key)?.draft?.let { protect(null, it.photo, kept) }

    return record != null
}

private fun CardFiles.protect(local: String?, key: String?, kept: MutableSet<File>) {
    if (local != null) kept.add(image(local))

    if (key != null) {
        kept.add(photo(key))
        original(key)?.let(kept::add)
    }
}
