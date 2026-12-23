package com.novelrealm.mobile.core.data.composer

import java.io.File

private const val NAME = "post"

/**
 * The post being written, kept beside the other drafts of the account that opened the composer. [earlier] is the slot
 * where version 1.11 kept it, which moves here the first time it is read.
 */
class ComposerDraftStore(private val folder: DraftFolder?, private val earlier: PostDraftStore) {
    suspend fun load(): PostDraft? = folder?.let { it.load(NAME, PostDraft.serializer()) ?: moved(it) }

    /** Keeps [draft], or forgets the kept one when nothing worth keeping is left. */
    fun save(draft: PostDraft) {
        folder?.save(NAME, PostDraft.serializer(), draft.takeUnless { it.isEmpty })
    }

    /** [draft] left as a post: only what waited behind its review is still to publish. */
    fun published(draft: PostDraft) {
        draft.staying()?.let(::save) ?: folder?.clear(NAME)
    }

    private suspend fun moved(folder: DraftFolder): PostDraft? {
        val owner = folder.owner.toString()
        val kept = earlier.loadQueue(owner).firstOrNull() ?: return null

        if (folder.save(NAME, PostDraft.serializer(), kept).await() == true) earlier.saveQueue(emptyList(), owner)

        return kept
    }

    internal companion object {
        /** The pictures of the post [owner] was writing, for the account whose data leaves the phone. */
        fun pictures(drafts: LocalDraftStore, owner: Long): List<File> =
            drafts.stored(owner, NAME)?.let(::postDraft)?.images.orEmpty().map { File(it.path) }
    }
}
