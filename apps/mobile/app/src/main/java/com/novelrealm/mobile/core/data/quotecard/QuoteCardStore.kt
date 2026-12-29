package com.novelrealm.mobile.core.data.quotecard

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * The cards of one account on this device, one JSON file written atomically. The folder of the styles from before
 * the forge is deleted at the first open: that feature was never released, so nothing in it is migrated.
 */
class QuoteCardStore internal constructor(root: File, cache: File, private val legacy: File, account: String) {
    private val folder = File(root, digest(account))
    private val file = File(folder, "cards.json")
    private val cached = File(cache, digest(account))
    internal val photos = CardPhotoStore(cached, File(folder, "photos"))

    fun open(): CardArchive = synchronized(lock) {
        if (legacy.exists()) legacy.deleteRecursively()

        photos.pruneCache()

        readArchive(file).also { photos.pruneStored(it.photos()) }
    }

    /** Saves the card under [key]: the profile shows it from now on, and its draft is done with. */
    fun write(key: String, card: QuoteCard): CardArchive =
        change { it.copy(cards = it.cards + (key to card), drafts = it.drafts - key) }

    /** Keeps the changes not saved yet under [key]; a draft equal to the card saved is no draft. */
    fun draft(key: String, card: QuoteCard): CardArchive = change { archive ->
        if (archive.cards[key] == card) archive.copy(drafts = archive.drafts - key)
        else archive.copy(drafts = archive.drafts + (key to card))
    }

    fun remember(look: CardLook, ratio: CardRatio): CardArchive =
        change { it.copy(lastLook = look, lastRatio = ratio) }

    fun saveLook(look: CardLook): CardArchive = change { archive ->
        if (look !in archive.looks && archive.looks.size >= CardArchive.MAX_LOOKS) return@change archive

        archive.copy(looks = listOf(look) + (archive.looks - look))
    }

    fun removeLook(look: CardLook): CardArchive = change { it.copy(looks = it.looks - look) }

    fun restoreLook(look: CardLook, index: Int): CardArchive = change { archive ->
        val others = archive.looks - look
        val looks = others.toMutableList().apply { add(index.coerceIn(0, others.size), look) }

        archive.copy(looks = looks.take(CardArchive.MAX_LOOKS))
    }

    fun hinted(): CardArchive = change { it.copy(hinted = true) }

    /** Remembers what the server now holds of the card under [key]. */
    fun pushed(key: String, push: CardPush): CardArchive = change { it.copy(pushed = it.pushed + (key to push)) }

    private fun change(transform: (CardArchive) -> CardArchive): CardArchive = synchronized(lock) {
        val current = readArchive(file)
        val next = transform(current)

        if (next != current) {
            photos.preserve(next.photos())
            writeArchive(folder, file, next)
        }

        next
    }

    companion object {
        private val lock = Any()

        internal val json = Json { ignoreUnknownKeys = true }

        internal fun erase(store: QuoteCardStore) {
            synchronized(lock) {
                store.folder.deleteRecursively()
                store.cached.deleteRecursively()
            }
        }

        /** The key of a card without a known quote: its novel, chapter and text. */
        fun passageKey(novelId: Long, chapter: Int, original: String): String =
            "passage/${digest("$novelId/$chapter/$original")}"

        fun quoteKey(quoteId: Long): String = "quote/$quoteId"

        internal fun digest(value: String): String =
            MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
    }
}

/** An unreadable file is set aside as `.bad` rather than lost, and the forge starts from an empty archive. */
private fun readArchive(file: File): CardArchive {
    if (!file.exists()) return CardArchive()

    return try {
        QuoteCardStore.json.decodeFromString(CardArchive.serializer(), file.readText())
    } catch (_: SerializationException) {
        file.renameTo(File(file.parentFile, "${file.name}.bad"))
        CardArchive()
    } catch (_: IllegalArgumentException) {
        file.renameTo(File(file.parentFile, "${file.name}.bad"))
        CardArchive()
    }
}

private fun writeArchive(folder: File, file: File, archive: CardArchive) {
    folder.mkdirs()

    val temp = File.createTempFile("cards-", ".tmp", folder)

    try {
        temp.outputStream().use {
            it.write(QuoteCardStore.json.encodeToString(CardArchive.serializer(), archive).toByteArray(Charsets.UTF_8))
            it.fd.sync()
        }

        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        temp.delete()
    }
}
