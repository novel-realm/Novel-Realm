package com.novelrealm.mobile.core.data.communitypick

import kotlin.time.Instant

/**
 * A novel of the phone a picker of the community offers: its title, cover and author, whether it is in the library,
 * the server's work once the link lane linked it, and the chapter read last, if any, and when.
 */
data class PickNovel(
    val novelId: Long,
    val title: String,
    val cover: String?,
    val author: String?,
    val favorite: Boolean,
    val serverNovelId: Long?,
    val lastRead: PickChapter?,
    val readAt: Instant? = null,
)

data class PickedNovel(val title: String, val cover: String?)

/** A chapter of the phone a post or a message may name; its [number] is null when its site gives it none. */
data class PickChapter(val chapterId: Long, val name: String, val number: Double?, val read: Boolean = false)

/** A shelf of the member, with its library novels, and the server's id that sharing it takes once the sync gave it. */
data class PickShelf(
    val categoryId: Long,
    val name: String,
    val position: Long,
    val serverCategoryId: Long?,
    val novels: Long,
)

/** The server's ids of a novel of the phone and of one of its chapters, which a post, a message or a showcase sends. */
data class LinkedBook(val serverNovelId: Long, val serverEditionId: Long, val serverChapterId: Long? = null)
