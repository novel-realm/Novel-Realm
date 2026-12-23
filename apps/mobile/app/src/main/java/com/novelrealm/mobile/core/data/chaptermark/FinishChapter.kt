package com.novelrealm.mobile.core.data.chaptermark

import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import kotlin.time.Clock

/**
 * The reader's only way to finish a chapter: read, and the time it was finished. A mark made from a list sets the read
 * mark alone. The reading calendar counts every finish, so a chapter read again keeps the day it was finished before,
 * or, when it had no finish yet, the day it was read or marked read first.
 */
class FinishChapter(
    private val chapterRepository: ChapterRepository,
    private val onFinished: () -> Unit = {},
    private val clock: Clock = Clock.System,
) {

    suspend fun await(chapterId: Long) {
        chapterRepository.update(ChapterUpdate(chapterId) {
            read = true
            finishedAt = clock.now()
        })

        // A chapter just finished reaches the server at once, so that its comments unveil.
        onFinished()
    }
}
