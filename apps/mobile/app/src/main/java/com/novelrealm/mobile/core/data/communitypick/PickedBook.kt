package com.novelrealm.mobile.core.data.communitypick

import com.novelrealm.mobile.core.data.novel.NovelCover
import kotlin.time.Instant

data class PickNovel(
    val novelId: Long,
    val title: String,
    val artwork: NovelCover,
    val author: String?,
    val serverNovelId: Long?,
    val readAt: Instant?,
)

data class PickedNovel(val title: String, val cover: String?, val author: String?)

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
