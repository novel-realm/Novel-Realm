package com.novelrealm.mobile.core.data.composer

import java.io.File
import java.io.IOException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * The queue of posts the outbox sends, one per account, in the file its [slot] names. It is written whole, through a
 * temporary file, so a crash never leaves half of one.
 */
class PostDraftStore(private val root: File, private val account: () -> String?, private val slot: String) {
    private val queue = ListSerializer(PostDraft.serializer())

    /** The account signed in now, whose slot the calls that name none use. */
    fun owner(): String? = account()

    /**
     * The posts the outbox holds for [owner], who may have signed out since, in the order they were published. The
     * slot of a build that held one post reads as a queue of that post.
     */
    fun loadQueue(owner: String?): List<PostDraft> = synchronized(this) {
        val text = file(owner)?.let(::read) ?: return emptyList()

        decoded { json.decodeFromString(queue, text) } ?: listOfNotNull(postDraft(text))
    }

    /** Keeps the posts of [owner]'s queue, whole, or forgets the slot once none is left. */
    fun saveQueue(posts: List<PostDraft>, owner: String?) {
        synchronized(this) {
            val file = file(owner) ?: return

            if (posts.isEmpty()) file.delete() else write(file, json.encodeToString(queue, posts))
        }
    }

    /** The queue of [owner] and its images leave the phone, including after sign-out. */
    @Synchronized
    internal fun erase(owner: String) {
        val images = File(root, "images")
        val slotFile = file(owner) ?: return

        loadQueue(owner).flatMap { it.images }.map { File(it.path) }
            .filter { it.parentFile == images }.forEach { it.delete() }
        slotFile.delete()
        File(slotFile.path + ".tmp").delete()
    }

    private fun file(owner: String?): File? = owner?.let { File(root, "$slot-${it.hashCode().toUInt()}.json") }
}

private val json = Json { ignoreUnknownKeys = true }

/** The post [text] holds, or null for a text this version cannot read. */
internal fun postDraft(text: String): PostDraft? = decoded { json.decodeFromString<PostDraft>(text) }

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
