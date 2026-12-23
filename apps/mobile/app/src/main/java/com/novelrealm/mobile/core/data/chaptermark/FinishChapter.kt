package com.novelrealm.mobile.core.data.chaptermark

import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import kotlin.time.Clock

/**
 * The reader's only way to finish a chapter: read, and the time it was finished, which the reading calendar counts. A
 * mark made from a list sets the read mark alone. A chapter read again moves to the day it is finished again.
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
