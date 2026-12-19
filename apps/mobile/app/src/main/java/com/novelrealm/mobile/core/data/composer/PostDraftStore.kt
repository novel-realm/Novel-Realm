package com.novelrealm.mobile.core.data.composer

import java.io.File
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * A draft of one account on this device: the one being written, kept silently between two openings of the composer,
 * or, in another [slot], the queue of posts the outbox sends; and whether the spoiler hint was shown. A slot is
 * written whole, through a temporary file, so a crash never leaves half of one.
 */
class PostDraftStore(private val root: File, private val account: () -> String?, private val slot: String) {
    private val json = Json { ignoreUnknownKeys = true }
    private val queue = ListSerializer(PostDraft.serializer())

    /** The account signed in now, whose slot the calls that name none use. */
    fun owner(): String? = account()

    fun load(): PostDraft? = synchronized(this) {
        val text = file(account())?.let(::read) ?: return null

        decoded { json.decodeFromString<PostDraft>(text) }
    }

    /**
     * The posts the outbox holds for [owner], who may have signed out since, in the order they were published. The
     * slot of a build that held one post reads as a queue of that post.
     */
    fun loadQueue(owner: String?): List<PostDraft> = synchronized(this) {
        val text = file(owner)?.let(::read) ?: return emptyList()

        decoded { json.decodeFromString(queue, text) } ?: decoded { listOf(json.decodeFromString<PostDraft>(text)) }
            .orEmpty()
    }

    /** Keeps the posts of [owner]'s queue, whole, or forgets the slot once none is left. */
    fun saveQueue(posts: List<PostDraft>, owner: String?) {
        synchronized(this) {
            val file = file(owner) ?: return

            if (posts.isEmpty()) file.delete() else write(file, json.encodeToString(queue, posts))
        }
    }

    /** Keeps [draft], or forgets the kept one and its images when nothing worth keeping is left. */
    fun save(draft: PostDraft) {
        if (draft.isEmpty) {
            discard(load())
        } else {
            val text = json.encodeToString(PostDraft.serializer(), draft)

            synchronized(this) { file(account())?.let { write(it, text) } }
        }
    }

    /** Forgets the draft; its images go with it unless [keepImages], when the outbox still needs them. */
    fun discard(draft: PostDraft? = load(), keepImages: Boolean = false) {
        synchronized(this) { file(account())?.delete() }

        if (!keepImages) draft?.images?.forEach { File(it.path).delete() }
    }

    /** Both the draft and the queue can be read as a queue, including after sign-out. */
    @Synchronized
    internal fun erase(owner: String) {
        val images = File(root, "images")
        val slotFile = file(owner) ?: return

        loadQueue(owner).flatMap { it.images }.map { File(it.path) }
            .filter { it.parentFile == images }.forEach { it.delete() }
        slotFile.delete()
        File(slotFile.path + ".tmp").delete()
    }

    var hinted: Boolean
        get() = flag().exists()
        set(value) {
            if (value) flag().apply { parentFile?.mkdirs() }.createNewFile() else flag().delete()
        }

    private fun flag() = File(root, "spoiler-hint")

    private fun file(owner: String?): File? = owner?.let { File(root, "$slot-${it.hashCode().toUInt()}.json") }
}

/** True once [text] replaced what [file] held, through a temporary file so that a crash never leaves half. */
internal fun write(file: File, text: String): Boolean = try {
    file.parentFile?.mkdirs()

    val temporary = File(file.path + ".tmp")
    temporary.writeText(text)
    temporary.renameTo(file)
} catch (_: IOException) {
    false
}

/** What [file] holds, or null when it does not exist or cannot be read. */
internal fun read(file: File): String? = try {
    if (file.exists()) file.readText() else null
} catch (_: IOException) {
    null
}

/** What [decode] reads, or null for a text it cannot: a [SerializationException] is an [IllegalArgumentException]. */
internal fun <T> decoded(decode: () -> T): T? = try {
    decode()
} catch (_: IllegalArgumentException) {
    null
}
