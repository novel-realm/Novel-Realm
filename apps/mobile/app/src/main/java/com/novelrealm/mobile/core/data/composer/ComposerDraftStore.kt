package com.novelrealm.mobile.core.data.composer

import com.novelrealm.client.model.SocialPostResponse
import java.io.File
import kotlinx.serialization.Serializable

private const val NAME = "post"
private const val EDIT = "post-edit"

@Serializable
private data class SavedEdit(val id: Long, val version: String, val text: String, val spoiler: Boolean,
    val mentions: Map<Long, String>, val book: DraftBook?)

/**
 * The post being written, kept beside the other drafts of the account that opened the composer. [earlier] is the slot
 * where version 1.11 kept it, which moves here the first time it is read.
 */
class ComposerDraftStore(private val folder: DraftFolder?, private val earlier: PostDraftStore) {
    private var hasEdit = false
    val owner: String? get() = folder?.owner?.toString()

    suspend fun load(): PostDraft? = folder?.let { it.load(NAME, PostDraft.serializer()) ?: moved(it) }

    /** Keeps [draft], or forgets the kept one when nothing worth keeping is left. */
    fun save(draft: PostDraft) {
        folder?.save(NAME, PostDraft.serializer(), draft.takeUnless { it.isEmpty && !it.spoiler })
    }

    /** [draft] left as a post: only what waited behind its review or quote is still to publish. */
    fun published(draft: PostDraft) {
        draft.staying()?.let(::save) ?: folder?.clear(NAME)
    }

    internal fun owns(post: SocialPostResponse) = folder?.owner == post.author.id && folder.isActive()

    /** Only the editable fields survive. Attachments always come from the current publication. */
    internal suspend fun resume(post: SocialPostResponse, original: PostDraft): PostDraft {
        val kept = folder?.load<SavedEdit>(EDIT, SavedEdit.serializer())
            ?.takeIf { it.id == post.id && it.version == post.updatedAt }

        hasEdit = kept != null

        if (kept == null) return original

        return original.copy(text = kept.text, spoiler = kept.spoiler, mentions = kept.mentions, book = kept.book)
    }

    internal fun keep(post: SocialPostResponse, draft: PostDraft) {
        val edit = SavedEdit(post.id, post.updatedAt, draft.text, draft.spoiler, draft.mentions, draft.book)

        hasEdit = true
        folder?.save(EDIT, SavedEdit.serializer(), edit)
    }

    internal fun discardEdit() {
        if (hasEdit) folder?.clear(EDIT)
        hasEdit = false
    }

    private suspend fun moved(folder: DraftFolder): PostDraft? {
        val owner = folder.owner.toString()
        val kept = earlier.loadQueue(owner).firstOrNull() ?: return null

        if (folder.save(NAME, PostDraft.serializer(), kept).await() == true) earlier.saveQueue(emptyList(), owner)

        return kept
    }

    internal companion object {
        fun stored(drafts: LocalDraftStore, owner: Long) = drafts.stored(owner, NAME)?.let(::postDraft)

        /** The pictures of the post [owner] was writing, for the account whose data leaves the phone. */
        fun pictures(drafts: LocalDraftStore, owner: Long): List<File> =
            stored(drafts, owner)?.images.orEmpty().map { File(it.path) }
    }
}
