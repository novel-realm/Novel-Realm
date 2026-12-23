package com.novelrealm.mobile.core.data.chapter

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.database.profile.DatabaseHandler

/**
 * How far the member read each chapter. The reader saves every two seconds into a table of its own, so that these
 * writes wake neither the library nor the novel screen, whose queries do not read it.
 */
class PositionRepository(private val handler: DatabaseHandler) {

    suspend fun getPosition(chapterId: Long): ChapterPosition? = handler.await {
        chapter_positionQueries.getPosition(chapterId, positionOf).awaitAsOneOrNull()
    }

    suspend fun setPosition(chapterId: Long, position: ChapterPosition) = handler.write {
        database.chapter_positionQueries.set(chapterId, position.block, position.blockOffset, stamp)
    }
}

/** Reads a row of `chapter_position` as its place in the text, without the sync's columns. */
internal val positionOf = { _: Long, block: Long, blockOffset: Long, _: Long, _: Boolean, _: Long ->
    ChapterPosition(block, blockOffset)
}
